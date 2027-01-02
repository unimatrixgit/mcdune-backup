"""Copy only the current Sietch Tabr chunks into fresh region containers, without editing NBT."""
import hashlib,json,math,struct
from pathlib import Path

# Native pasted schematic: origin (792,69,1480), size 88x60x72, offset (-44,-7,-66).
# Three chunks of existing surroundings protect the actual build from neighbouring populators.
CORE={(x,z)for x in range(46,53)for z in range(88,93)}
PRESERVE={(x,z)for x in range(43,56)for z in range(85,96)}
SECTOR=4096

def require(ok,message):
 if not ok:raise ValueError(message)

def records(path,selection):
 result={};external={}
 if not path.exists():return result,external
 require(path.is_file()and not path.is_symlink(),'Invalid source region')
 data=path.read_bytes();require(len(data)>=8192,'Malformed region header')
 _,rx,rz,_=path.name.split('.');rx,rz=int(rx),int(rz)
 for x,z in selection:
  if (x//32,z//32)!=(rx,rz):continue
  index=(z%32)*32+x%32;entry=data[index*4:index*4+4];offset=int.from_bytes(entry[:3],'big');count=entry[3]
  if not offset:continue
  require(offset>=2 and count>0 and offset*SECTOR+5<=len(data),'Invalid selected record allocation')
  length=struct.unpack_from('>I',data,offset*SECTOR)[0]
  require(1<=length<=count*SECTOR-4 and offset*SECTOR+length+4<=len(data),'Invalid selected record length')
  record=data[offset*SECTOR:offset*SECTOR+length+4];compression=record[4]
  require(compression&127 in [1,2,3],'Unsupported compression')
  if compression&128:
   name=f'c.{x}.{z}.mcc';source=path.parent/name
   require(source.is_file()and not source.is_symlink(),'Missing selected external record')
   external[name]=source.read_bytes()
  result[(x,z)]={'record':record,'timestamp':data[4096+index*4:4100+index*4]}
 return result,external

def write(path,rows):
 require(not path.exists(),'Destination region already exists')
 locations=bytearray(SECTOR);timestamps=bytearray(SECTOR);body=bytearray();offset=2
 for (x,z),row in sorted(rows.items()):
  record=row['record'];count=math.ceil(len(record)/SECTOR)
  require(count<=255,'Selected record needs external storage')
  index=(z%32)*32+x%32;locations[index*4:index*4+4]=offset.to_bytes(3,'big')+bytes([count])
  timestamps[index*4:index*4+4]=row['timestamp'];body+=record+b'\0'*(count*SECTOR-len(record));offset+=count
 path.write_bytes(locations+timestamps+body)

def preserve(world_dimension,destination):
 world_dimension=Path(world_dimension).resolve();destination=Path(destination).resolve()
 require(not destination.exists(),'Destination preservation directory already exists')
 require(all((world_dimension/kind).is_dir()and not(world_dimension/kind).is_symlink()for kind in ['region','entities','poi']),'Native world folders missing')
 destination.mkdir(parents=True,mode=0o700)
 proof={'preservedChunks':sorted([list(p)for p in PRESERVE]),'coreChunks':sorted([list(p)for p in CORE]),'folders':{}}
 region_names={f'r.{x//32}.{z//32}.mca'for x,z in PRESERVE}
 for kind in ['region','entities','poi']:
  out=destination/kind;out.mkdir(mode=0o700);details={};all_rows=set()
  for name in sorted(region_names):
   rows,external=records(world_dimension/kind/name,PRESERVE);all_rows.update(rows)
   if not rows:continue
   write(out/name,rows)
   for filename,data in external.items():(out/filename).write_bytes(data)
   restored,restored_external=records(out/name,PRESERVE)
   require(rows==restored and external==restored_external,'Preserved records changed')
   details[name]={'chunks':len(rows),'payloadSha256':{f'{x},{z}':hashlib.sha256(row['record']).hexdigest()for (x,z),row in rows.items()},'externalSha256':{n:hashlib.sha256(raw).hexdigest()for n,raw in external.items()}}
  if kind=='region':require(PRESERVE<=all_rows,'Existing Tabr core or preservation buffer chunks missing; reset prohibited')
  proof['folders'][kind]=details
 (destination/'proof.json').write_text(json.dumps(proof,indent=2));return proof
