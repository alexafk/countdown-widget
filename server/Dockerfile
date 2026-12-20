FROM alpine:latest

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    TZ=Asia/Shanghai

RUN (sed -i 's|dl-cdn.alpinelinux.org|mirrors.cloud.tencent.com|g' /etc/apk/repositories || true) \
    && (apk add --no-cache python3 ffmpeg tzdata curl \
        || (sed -i 's|mirrors.cloud.tencent.com|dl-cdn.alpinelinux.org|g' /etc/apk/repositories && apk add --no-cache python3 ffmpeg tzdata curl)) \
    && ln -snf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

WORKDIR /app
COPY sph_parser_server.py /app/sph_parser_server.py

EXPOSE 8787

CMD ["python3", "/app/sph_parser_server.py"]
