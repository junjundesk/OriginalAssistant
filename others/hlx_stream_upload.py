#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
HLX 图片流式上传。

特点：
- 只依赖 Python 标准库；
- 从网络图片 URL 边读边上传，不保存到本地文件；
- 默认 8KB 缓冲，不把整张图片读进内存；
- 复刻 OriginalAssistant 里的上传签名逻辑。

用法：
  python others/hlx_stream_upload.py --key "<hlx_key>" --url "https://example.com/a.jpg"

作为函数使用：
  from others.hlx_stream_upload import upload_image_stream
  result = upload_image_stream(key, image_url)
"""

from __future__ import annotations

import argparse
import hashlib
import http.client
import json
import mimetypes
import time
import urllib.parse
import urllib.request
from typing import Any, Dict, Optional


UPLOAD_HOST = "upload.huluxia.com"
UPLOAD_PATH = "/upload/v3/image"
UPLOAD_SECRET = "my_sign@huluxia.com"
DEFAULT_CHUNK_SIZE = 8192


class HlxStreamUploadError(RuntimeError):
    pass


def make_upload_sign(key: str, timestamp_ms: str) -> str:
    """
    等价于 Android 代码 HLXUtils.sign(map)：
    _key、timestamp、use_type 按 key 字典序拼接，末尾追加 secret 后 MD5 大写。
    """
    raw = f"_key={key}&timestamp={timestamp_ms}&use_type=1&secret={UPLOAD_SECRET}"
    return hashlib.md5(raw.encode("utf-8")).hexdigest().upper()


def guess_filename(image_url: str, fallback: str = "remote-image") -> str:
    path = urllib.parse.urlparse(image_url).path
    name = path.rsplit("/", 1)[-1] if path else ""
    if not name or "." not in name:
        return fallback + ".jpg"
    return name


def upload_image_stream(
    key: str,
    image_url: str,
    *,
    filename: Optional[str] = None,
    chunk_size: int = DEFAULT_CHUNK_SIZE,
    remote_user_agent: str = "Mozilla/5.0",
    upload_timeout: int = 60,
) -> Dict[str, Any]:
    """
    流式上传网络图片到 HLX 上传接口。

    注意：当前实现要求远程图片响应带 Content-Length，这样才能给上传接口设置
    multipart 的总 Content-Length；否则无法保证目标服务接受请求。
    """
    filename = filename or guess_filename(image_url)

    remote_req = urllib.request.Request(
        image_url,
        headers={"User-Agent": remote_user_agent},
    )

    with urllib.request.urlopen(remote_req, timeout=upload_timeout) as remote_resp:
        remote_len_raw = remote_resp.headers.get("Content-Length")
        if not remote_len_raw:
            raise HlxStreamUploadError("remote image response has no Content-Length")

        remote_len = int(remote_len_raw)
        remote_content_type = (
            remote_resp.headers.get("Content-Type")
            or mimetypes.guess_type(filename)[0]
            or "application/octet-stream"
        )

        timestamp_ms = str(int(time.time() * 1000))
        sign = make_upload_sign(key, timestamp_ms)
        query = urllib.parse.urlencode(
            {
                "_key": key,
                "timestamp": timestamp_ms,
                "use_type": "1",
                "sign": sign,
            }
        )

        boundary = f"----CodexStreamBoundary{int(time.time() * 1000000):x}"
        multipart_prefix = (
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="_key"\r\n\r\n'
            f"key_10\r\n"
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            f"Content-Type: {remote_content_type}\r\n\r\n"
        ).encode("utf-8")
        multipart_suffix = f"\r\n--{boundary}--\r\n".encode("utf-8")
        content_length = len(multipart_prefix) + remote_len + len(multipart_suffix)

        conn = http.client.HTTPConnection(UPLOAD_HOST, 80, timeout=upload_timeout)
        try:
            conn.putrequest("POST", f"{UPLOAD_PATH}?{query}")
            conn.putheader("App", "true")
            conn.putheader("User-Agent", "okhttp/4.9.3 APP_Original_Assistant")
            conn.putheader("Content-Type", f"multipart/form-data; boundary={boundary}")
            conn.putheader("Content-Length", str(content_length))
            conn.endheaders()

            conn.send(multipart_prefix)
            streamed = 0
            while True:
                chunk = remote_resp.read(chunk_size)
                if not chunk:
                    break
                streamed += len(chunk)
                conn.send(chunk)
            conn.send(multipart_suffix)

            resp = conn.getresponse()
            body = resp.read().decode("utf-8", "replace")
        finally:
            conn.close()

    if streamed != remote_len:
        raise HlxStreamUploadError(f"remote stream truncated: {streamed}/{remote_len}")

    try:
        result = json.loads(body)
    except json.JSONDecodeError as exc:
        raise HlxStreamUploadError(f"non-json upload response: {body}") from exc

    result["_http_status"] = resp.status
    result["_streamed_bytes"] = streamed
    result["_filename"] = filename
    result["_content_type"] = remote_content_type
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description="Stream upload remote image to HLX")
    parser.add_argument("--key", required=True, help="HLX _key/session key")
    parser.add_argument("--url", required=True, help="remote image URL")
    parser.add_argument("--filename", help="multipart filename, default from URL")
    parser.add_argument("--chunk-size", type=int, default=DEFAULT_CHUNK_SIZE)
    args = parser.parse_args()

    result = upload_image_stream(
        args.key,
        args.url,
        filename=args.filename,
        chunk_size=args.chunk_size,
    )
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0 if result.get("status") == 1 else 1


if __name__ == "__main__":
    raise SystemExit(main())
