"""Assemble the checked-in adapter task fragments into a standalone FTB chapter."""
from pathlib import Path
import argparse
import re

def generate(workspace, version):
    groups = ['Refined-Storage'] if version == '26.1.2' else ['Create','Mekanism','AE2','Refined-Storage']
    suffix = 'json5' if version == '26.1.2' else 'snbt'
    comma = ',' if version == '26.1.2' else ''
    # IDs and positions are save data. Append new examples without renumbering existing ones.
    names = {'Create':['basin','committed-output'],
             'Mekanism':['miner-and-smelter','qio-route','chemical-debits'],
             'AE2':['components','requests'],
             'Refined-Storage':['components','orders','traffic']}
    order = [(a,b) for a in groups for b in names[a] if b!='chemical-debits']
    if version=='1.21.1':
        order.append(('Mekanism','chemical-debits'))
    quests = []
    seen = set()
    for row, adapter in enumerate(groups):
        folder = workspace/('Questweft-' + adapter)/('neoforge-' + version)/'examples'
        files = [folder/(name+'.'+suffix) for name in names[adapter]]
        if not files:
            raise ValueError('Missing fragments in ' + str(folder))
        for col, fragment in enumerate(files):
            text = fragment.read_text().strip()
            ids = re.findall(r'"?id"?\s*:\s*"([A-Fa-f0-9]{16})"', text)
            if not ids or not text.startswith('{') or not text.endswith('}'):
                raise ValueError(fragment)
            for key in ids:
                if int(key,16) in seen:
                    raise ValueError('Duplicate task ' + key)
                seen.add(int(key,16))
            title = adapter.replace('-', ' ') + ' / ' + fragment.stem.replace('-', ' ').title()
            fields = [f'"id": "{0x51BE001+order.index((adapter, fragment.stem)):016X}"', f'"x": {col*2}.0', f'"y": {row*2}.0',
                      f'"title": "{title}"', text[1:-1].strip()]
            quests.append('    {\n      ' + (comma+'\n      ').join(fields) + '\n    }')
    header = ['"id": "00000000051BF001"', '"filename": "adapter_workshop"', '"group": ""', '"order_index": 8',
              '"quests": [\n' + (comma+'\n').join(quests) + '\n  ]']
    return '{\n  ' + (comma+'\n  ').join(header) + '\n}\n'

if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('version', choices=['1.21.1', '26.1.2'])
    cli.add_argument('workspace', type=Path)
    args = cli.parse_args()
    print(generate(args.workspace,args.version), end='')
