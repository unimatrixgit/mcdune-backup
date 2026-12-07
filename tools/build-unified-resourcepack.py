"""Build the ONE complete server-owned DuneRealms central resource pack."""
import argparse
import json
from pathlib import Path
from plugin_resource_pack import build,client_assets
if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source',required=True);parser.add_argument('--output',type=Path,required=True)
    parser.add_argument('--client',type=Path);parser.add_argument('--cache',type=Path,default=Path('build/resourcepack-cache'))
    args=parser.parse_args();result=build(args.output,args.source,client_assets(args.cache,args.client))
    print(json.dumps({key:value for key,value in result.items() if key not in ('inputs','replacedAssetPaths')},indent=2))
