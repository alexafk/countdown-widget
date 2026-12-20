#!/usr/bin/env python3
"""
B倒计时 - 轻量自建微信视频号解析服务（零第三方依赖，仅用 Python 3 标准库）。
功能：
1. GET  /health           -> 健康检查，返回 {"status": "ok", "mode": "cmd|preview"}
2. POST /parse            -> 接收 {"url": "https://weixin.qq.com/sph/..."}
                             若配置了 SPH_CMD 且 Cookie 有效，执行命令下载无水印 MP4 与元数据；
                             若 Cookie 未配置或过期，自动回退 SPH_META_CMD (--meta-only) 或公开预览页元数据。
3. GET  /media/<filename> -> 托管解析好的无水印 MP4 与封面图片，支持 HTTP Range 分段播放。
"""

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote
import hashlib
import html
import json
import os
import re
import subprocess
import time
import urllib.request


HOST = os.environ.get("SPH_HOST", "0.0.0.0")
PORT = int(os.environ.get("SPH_PORT", "8787"))
AUTH_TOKEN = os.environ.get("SPH_TOKEN", "").strip()
PUBLIC_BASE_URL = os.environ.get("SPH_PUBLIC_BASE_URL", "").strip().rstrip("/")
MEDIA_DIR = Path(os.environ.get("SPH_MEDIA_DIR", "./sph_media")).resolve()
COOKIE_FILE = Path(
    os.environ.get("SPH_COOKIE_FILE", "~/.config/sph-download/yuanbao.cookie")
).expanduser()
SPH_CMD = os.environ.get("SPH_CMD", "").strip()
SPH_META_CMD = os.environ.get("SPH_META_CMD", "").strip()
CMD_TIMEOUT = int(os.environ.get("SPH_CMD_TIMEOUT", "120"))

MOBILE_UA = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
)


def parse_public_preview(url: str) -> dict:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": MOBILE_UA,
            "Accept-Language": "zh-CN,zh;q=0.9",
        },
    )
    with urllib.request.urlopen(req, timeout=15) as resp:
        raw = resp.read(2 * 1024 * 1024)
    text = raw.decode("utf-8", errors="replace")

    def find_meta(prop_name: str) -> str:
        for m in re.finditer(r"<meta\b([^>]*?)>", text, flags=re.I | re.S):
            attrs = m.group(1)
            prop_m = re.search(r'(?:property|name)\s*=\s*["\']([^"\']+)["\']', attrs, flags=re.I)
            cont_m = re.search(r'content\s*=\s*["\']([^"\']*)["\']', attrs, flags=re.I)
            if prop_m and cont_m and prop_m.group(1).strip().lower() == prop_name.lower():
                return html.unescape(cont_m.group(1)).strip()
        return ""

    title = find_meta("og:title")
    if not title:
        tm = re.search(r"<title[^>]*>(.*?)</title>", text, flags=re.I | re.S)
        if tm:
            title = html.unescape(re.sub(r"<[^>]+>", "", tm.group(1))).strip()

    cover = find_meta("og:image")
    if cover.startswith("//"):
        cover = "https:" + cover

    return {
        "title": title,
        "author": find_meta("og:article:author") or find_meta("author"),
        "description": find_meta("og:description") or find_meta("description"),
        "coverUrl": cover,
        "videoUrl": "",
        "note": "当前仅返回公开页封面与文案。",
    }


def _has_valid_cookie() -> bool:
    try:
        return COOKIE_FILE.is_file() and COOKIE_FILE.stat().st_size > 10
    except Exception:
        return False


def _run_cmd_template(template: str, url: str, job_dir: Path, key: str) -> subprocess.CompletedProcess:
    cmd = template.format(url=url, out_dir=str(job_dir), key=key)
    return subprocess.run(
        cmd,
        shell=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        timeout=CMD_TIMEOUT,
        text=True,
    )


def run_external_cmd(url: str, base_url: str) -> dict:
    key = hashlib.sha256(url.encode("utf-8")).hexdigest()[:12]
    job_dir = MEDIA_DIR / key
    job_dir.mkdir(parents=True, exist_ok=True)

    note = ""
    existing_mp4 = sorted(job_dir.rglob("*.mp4"), key=lambda p: p.stat().st_mtime, reverse=True)

    if not existing_mp4:
        cookie_ready = _has_valid_cookie()
        if cookie_ready and SPH_CMD:
            proc = _run_cmd_template(SPH_CMD, url, job_dir, key)
            existing_mp4 = sorted(job_dir.rglob("*.mp4"), key=lambda p: p.stat().st_mtime, reverse=True)
            if proc.returncode != 0 or not existing_mp4:
                if proc.returncode == 3:
                    note = "元宝 Cookie 已过期，已自动回退为公开元数据，请更新 yuanbao.cookie。"
                else:
                    err_tail = (proc.stderr or proc.stdout or "").strip()[-140:]
                    note = f"无水印下载未完成（退出码 {proc.returncode}: {err_tail}），已返回可用元数据。"
                if SPH_META_CMD:
                    _run_cmd_template(SPH_META_CMD, url, job_dir, key)
        elif SPH_META_CMD:
            _run_cmd_template(SPH_META_CMD, url, job_dir, key)
            note = "尚未配置元宝 Cookie，当前返回视频号封面与文案；配置后可解锁无水印 MP4。"
        elif SPH_CMD:
            proc = _run_cmd_template(SPH_CMD, url, job_dir, key)
            existing_mp4 = sorted(job_dir.rglob("*.mp4"), key=lambda p: p.stat().st_mtime, reverse=True)
            if proc.returncode != 0 and not existing_mp4:
                err_tail = (proc.stderr or proc.stdout or "").strip()[-160:]
                raise RuntimeError(f"解析命令退出码 {proc.returncode}: {err_tail}")

    result = {
        "title": "",
        "author": "",
        "description": "",
        "coverUrl": "",
        "videoUrl": "",
        "note": note,
    }

    # 递归读取嵌套目录中的 meta.json
    for json_file in sorted(job_dir.rglob("*.json"), key=lambda p: p.stat().st_mtime, reverse=True):
        try:
            data = json.loads(json_file.read_text(encoding="utf-8", errors="replace"))
            if isinstance(data, dict):
                result["title"] = str(data.get("title") or result["title"])
                result["author"] = str(
                    data.get("author") or data.get("nickname") or data.get("uploader") or result["author"]
                )
                result["description"] = str(
                    data.get("description")
                    or data.get("desc")
                    or data.get("caption")
                    or result["description"]
                )
                result["coverUrl"] = str(
                    data.get("coverUrl") or data.get("cover_url") or data.get("cover") or result["coverUrl"]
                )
                break
        except Exception:
            pass

    if existing_mp4:
        rel_mp4 = existing_mp4[0].relative_to(MEDIA_DIR).as_posix()
        result["videoUrl"] = f"{base_url}/media/{rel_mp4}"

    # 若有本地保存的封面图文件也可托管（即使已存在 video.mp4 也要补充 coverUrl）
    covers = sorted(
        [p for p in job_dir.rglob("*") if p.suffix.lower() in (".jpg", ".jpeg", ".png", ".webp")],
        key=lambda p: p.stat().st_mtime,
        reverse=True,
    )
    if covers and not result["coverUrl"]:
        rel_cov = covers[0].relative_to(MEDIA_DIR).as_posix()
        result["coverUrl"] = f"{base_url}/media/{rel_cov}"

    # 若外部命令仍缺少标题或封面，补充抓一次公开页元数据
    if not result["title"] or not result["coverUrl"]:
        try:
            pub = parse_public_preview(url)
            result["title"] = result["title"] or pub["title"]
            result["author"] = result["author"] or pub["author"]
            result["description"] = result["description"] or pub["description"]
            result["coverUrl"] = result["coverUrl"] or pub["coverUrl"]
        except Exception:
            pass

    if (not result["title"] or result["title"] == "视频号") and result["description"]:
        first_line = result["description"].splitlines()[0].strip()
        result["title"] = first_line[:80]

    return result


class SphHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        print(f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] {self.address_string()} {fmt % args}")

    def _check_auth(self) -> bool:
        if not AUTH_TOKEN:
            return True
        auth = self.headers.get("Authorization", "").strip()
        if auth == f"Bearer {AUTH_TOKEN}":
            return True
        self._send_json(401, {"error": "unauthorized"})
        return False

    def _send_json(self, code: int, payload: dict):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _infer_base_url(self) -> str:
        if PUBLIC_BASE_URL:
            return PUBLIC_BASE_URL
        host = self.headers.get("Host", f"127.0.0.1:{PORT}")
        proto = self.headers.get("X-Forwarded-Proto", "http")
        return f"{proto}://{host}".rstrip("/")

    def do_GET(self):
        path = self.path.split("?", 1)[0]
        if path == "/health":
            if not self._check_auth():
                return
            self._send_json(
                200,
                {
                    "status": "ok",
                    "mode": "cmd" if (SPH_CMD or SPH_META_CMD) else "preview",
                    "cookieConfigured": _has_valid_cookie(),
                },
            )
            return

        if path.startswith("/media/"):
            rel = unquote(path[len("/media/") :]).lstrip("/")
            target = (MEDIA_DIR / rel).resolve()
            if not str(target).startswith(str(MEDIA_DIR)) or not target.is_file():
                self._send_json(404, {"error": "not found"})
                return
            self._serve_file_with_range(target)
            return

        self._send_json(404, {"error": "not found"})

    def do_HEAD(self):
        path = self.path.split("?", 1)[0]
        if path == "/health":
            if not self._check_auth():
                return
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", "0")
            self.end_headers()
            return

        if path.startswith("/media/"):
            rel = unquote(path[len("/media/") :]).lstrip("/")
            target = (MEDIA_DIR / rel).resolve()
            if not str(target).startswith(str(MEDIA_DIR)) or not target.is_file():
                self.send_response(404)
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            self._serve_file_with_range(target, send_body=False)
            return

        self.send_response(404)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_POST(self):
        path = self.path.split("?", 1)[0]
        if path not in ("/parse", "/"):
            self._send_json(404, {"error": "not found"})
            return
        if not self._check_auth():
            return

        try:
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(min(length, 65536))
            req = json.loads(raw.decode("utf-8"))
            url = str(req.get("url", "")).strip()
        except Exception:
            self._send_json(400, {"error": "invalid json"})
            return

        if not url.startswith("http://") and not url.startswith("https://"):
            self._send_json(400, {"error": "invalid url"})
            return

        try:
            if SPH_CMD or SPH_META_CMD:
                data = run_external_cmd(url, self._infer_base_url())
            else:
                data = parse_public_preview(url)
            self._send_json(200, data)
        except Exception as e:
            self._send_json(500, {"error": str(e)})

    def _guess_content_type(self, file_path: Path) -> str:
        ext = file_path.suffix.lower()
        if ext in (".jpg", ".jpeg"):
            return "image/jpeg"
        if ext == ".png":
            return "image/png"
        if ext == ".webp":
            return "image/webp"
        return "video/mp4"

    def _serve_file_with_range(self, file_path: Path, send_body: bool = True):
        file_size = file_path.stat().st_size
        range_header = self.headers.get("Range", "")
        start = 0
        end = file_size - 1
        status = 200

        m = re.match(r"bytes=(\d+)-(\d*)", range_header)
        if m:
            start = int(m.group(1))
            if m.group(2):
                end = min(int(m.group(2)), file_size - 1)
            if start >= file_size:
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{file_size}")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            status = 206

        content_len = end - start + 1
        self.send_response(status)
        self.send_header("Content-Type", self._guess_content_type(file_path))
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(content_len))
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{file_size}")
        self.end_headers()

        if not send_body:
            return

        with file_path.open("rb") as f:
            f.seek(start)
            remaining = content_len
            while remaining > 0:
                chunk = f.read(min(65536, remaining))
                if not chunk:
                    break
                self.wfile.write(chunk)
                remaining -= len(chunk)


if __name__ == "__main__":
    MEDIA_DIR.mkdir(parents=True, exist_ok=True)
    server = ThreadingHTTPServer((HOST, PORT), SphHandler)
    print(f"SPH parser listening on http://{HOST}:{PORT} (mode={'cmd' if (SPH_CMD or SPH_META_CMD) else 'preview'})")
    server.serve_forever()
