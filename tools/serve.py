#!/usr/bin/env python3
"""Offer one validated voice file on a trusted LAN. No HA or robot commands."""
import argparse
import hashlib
import ipaddress
import json
import re
import secrets
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from zhuzhik import ROOT, check_stock, e

LAN = ipaddress.ip_network('192.168.1.0/24')


def load(args):
    if args.restore:
        check_stock(args.restore)
        return 'RU', args.restore.read_bytes()
    checks = json.loads((args.dir/'checksums.json').read_text(encoding='utf-8'))
    data = (args.dir/'JZ63.tar.gz').read_bytes()
    if (checks.get('lang_id') != 'JZ63' or checks.get('model') != 'dreame.vacuum.r9547h'
            or checks.get('firmware') != '4.3.9_3955' or checks.get('sha256') != e.digest(data)
            or not 10000000 <= len(data) <= 12500000):
        raise ValueError('Not a matching local build')
    return 'JZ63', data


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--host', type=ipaddress.IPv4Address, required=True)
    parser.add_argument('--entity', required=True)
    source = parser.add_mutually_exclusive_group()
    source.add_argument('--dir', type=Path, default=ROOT/'dist')
    source.add_argument('--restore', type=Path)
    args = parser.parse_args()
    if args.host not in LAN.hosts() or not re.fullmatch('vacuum[.][a-z0-9_]+',args.entity):
        parser.error('Use the serving computer LAN address and your vacuum entity ID')
    lang, data = load(args)
    route = '/'+secrets.token_urlsafe(24)+'/voice.tar.gz'

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_HEAD(self):
            if (ipaddress.ip_address(self.client_address[0]) not in LAN
                    or self.path != route):
                self.send_error(404)
                return
            self.send_response(200)
            self.send_header('Content-Type','application/gzip')
            self.send_header('Content-Length',str(len(data)))
            self.send_header('Cache-Control','no-store')
            self.end_headers()
            if self.command == 'GET':
                self.connection.settimeout(30)
                self.wfile.write(data)

        do_GET = do_HEAD

    with ThreadingHTTPServer((str(args.host),0), Handler) as server:
        server.timeout = 1
        print('Ссылка действует 3 минуты. Команда не отправлена. Ctrl+C для остановки.\n')
        print(f"""action: dreame_vacuum.vacuum_install_voice_pack
target:
  entity_id: {args.entity}
data:
  lang_id: "{lang}"
  url: "http://{args.host}:{server.server_port}{route}"
  md5: "{hashlib.md5(data).hexdigest()}"
  size: {len(data)}""", flush=True)
        end = time.monotonic() + 180
        while time.monotonic() < end:
            server.handle_request()


if __name__ == '__main__':
    try:
        main()
    except KeyboardInterrupt:
        pass
    except (OSError,ValueError) as err:
        raise SystemExit(str(err))
