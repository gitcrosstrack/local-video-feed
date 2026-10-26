#!/usr/bin/env python3
"""Generate binary checksums and CycloneDX Go-module inventory from the actual build."""
import hashlib, json, pathlib, subprocess, uuid
root = pathlib.Path(__file__).resolve().parents[1]
artifacts = sorted((root / 'dist').glob('lvf-*'))
(root / 'dist/SHA256SUMS').write_text(''.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n' for p in artifacts))
if artifacts:
    data = subprocess.check_output(['go', 'version', '-m', '-json', str(artifacts[0])], text=True)
    build = json.loads(data)
    components = [{'type': 'library', 'name': d['Path'], 'version': d['Version'], 'purl': f"pkg:golang/{d['Path']}@{d['Version']}"} for d in build.get('Deps', [])]
    (root / 'dist/sbom.cdx.json').write_text(json.dumps({'bomFormat':'CycloneDX','specVersion':'1.5','serialNumber':f'urn:uuid:{uuid.uuid4()}','version':1,'metadata':{'component':{'type':'application','name':'Local Video Feed Server','version':'0.1.0-dev'}},'components':components}, indent=2) + '\n')
