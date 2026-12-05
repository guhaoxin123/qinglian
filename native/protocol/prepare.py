#!/usr/bin/env python3
"""Stage selected pinned Mihomo adapters without changing the upstream tree."""
import hashlib, json, pathlib, shutil, sys
root = pathlib.Path(sys.argv[1]).resolve(strict=True)
ours = pathlib.Path(__file__).resolve().parent
out = root / 'littleoutbound'
bridge = root / 'littlebridge'
if out.exists() or bridge.exists():
    raise SystemExit('refusing to overwrite an existing staged package')
files = ['base.go', 'util.go', 'vless.go', 'tuic.go', 'hysteria2.go',
         'ech.go', 'jls.go', 'reality.go', 'restls.go', 'shadowtls.go']
out.mkdir()
evidence = []
for name in files:
    src = root / 'adapter' / 'outbound' / name
    data = src.read_bytes()
    (out / name).write_bytes(data)
    evidence.append({'path': 'adapter/outbound/' + name, 'sha256': hashlib.sha256(data).hexdigest()})
# VLESS shares transport option types with VMess, but not the VMess adapter.
vmess = (root / 'adapter/outbound/vmess.go').read_text()
start = vmess.index('type HTTPOptions struct {')
end = vmess.index('\nfunc (v *Vmess)', start)
(out / 'transport_options.go').write_text('package outbound\n\n' + vmess[start:end] + '\n')
evidence.append({'path': 'adapter/outbound/vmess.go', 'sha256': hashlib.sha256(vmess.encode()).hexdigest(), 'extract': 'HTTPOptions through WSOptions'})
bridge.mkdir()
for src in sorted((ours / 'src').glob('*.go')):
    shutil.copyfile(src, bridge / src.name)
(root / 'little-stage.json').write_text(json.dumps(evidence, indent=2) + '\n')
print('Staged %d pinned adapter files and Little bridge; upstream unchanged' % len(files))
