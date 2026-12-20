# 视频号无水印解析服务端部署指南

本目录提供零第三方依赖的轻量 HTTP 服务 [sph_parser_server.py](sph_parser_server.py)，可部署在与你的自建 Memos 同一台 Linux 服务器上（默认监听 `8787` 端口），配合 **B倒计时 `v1.8.0+`** 使用。

## 1. 快速启动（仅公开预览元数据模式）
```bash
export SPH_TOKEN="你的自定义随机密钥"
export SPH_PUBLIC_BASE_URL="http://43.143.1.177:8787"
python3 sph_parser_server.py
```

## 2. Docker Compose 部署（推荐，支持开机自启与健康检查）
1. 将本目录文件放到服务器 `/opt/sph-parser/`，并确保已下载 `ythx-101/sph-download` 到 `/opt/sph-download`。
2. 复制环境变量模板并填入密钥与公网地址：
   ```bash
   cp .env.example .env
   chmod 600 .env
   ```
3. 构建并后台启动容器（已配置 `restart: unless-stopped` 与 `healthcheck`）：
   ```bash
   docker compose up -d --build
   ```
4. 常用管理命令：
   ```bash
   docker ps --filter name=sph-parser          # 查看运行与健康状态
   docker logs -f --tail 100 sph-parser        # 实时查看日志
   docker compose restart                      # 重启服务
   docker compose up -d --build                # 更新代码后重建
   ```
   > 更新 `/home/ubuntu/.config/sph-download/yuanbao.cookie` 时，因已以只读卷挂载到容器 `/config`，无需重启容器即可生效。

## 3. 命令行直接启动（无 Docker 环境）
1. 在服务器上安装开源解析工具（如 `ythx-101/sph-download`）并按其说明配置好腾讯元宝网页版 Cookie。
2. 通过环境变量 `SPH_CMD` 指定解析命令模板（占位符 `{url}` 与 `{out_dir}`）：
   ```bash
   export SPH_TOKEN="你的自定义随机密钥"
   export SPH_PUBLIC_BASE_URL="http://YOUR_SERVER_IP:8787"
   export SPH_MEDIA_DIR="/opt/sph_media"
   export SPH_CMD='python3 /opt/sph-download/scripts/sph "{url}" --out "{out_dir}" --cookie-file "/root/.config/sph-download/yuanbao.cookie"'
   nohup python3 /opt/sph_parser_server.py > /var/log/sph_parser.log 2>&1 &
   ```
3. 记得在服务器安全组/防火墙放行 `8787` 端口（或通过 Nginx 反代到 HTTPS）。

## 4. 在 B倒计时 App 中配置
1. 打开 **B倒计时** → **微信收藏** → **自建 Memos 同步设置**。
2. 在 **视频号无水印解析服务（可选）** 中填写：
   - 解析地址：`http://43.143.1.177:8787/parse`
   - Bearer Token：与服务器 `SPH_TOKEN` 一致
3. 点击 **测试连接** 确认 Memos 与解析服务均显示 `✓`，点击 **保存设置**。
