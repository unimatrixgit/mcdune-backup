"""Replace only resource material grades; never regenerate custom issuance templates."""
import argparse,json
from pathlib import Path
def apply(catalogue,grades):
 old=json.loads(catalogue.read_text(encoding='utf-8'));new=json.loads(grades.read_text(encoding='utf-8'))
 if old.get('policy')!='s1-item-metadata-v1':raise ValueError('Wrong catalogue')
 for material,row in new.items():
  if row.get('itemClass')!='resource':
   if old['materialGrades'].get(material)!=row:raise ValueError('Non-resource grade changed: '+material)
   continue
  mark=row.get('equipmentMark');quality=row.get('quality')
  if not material.replace('_','').isalnum()or not isinstance(mark,int)or not 0<=mark<=14 or quality not in ['common','uncommon','rare','very_rare','legendary']or row.get('itemClass')!='resource':raise ValueError('Invalid resource grade')
 old['materialGrades'].update(new)
 catalogue.write_text(json.dumps(old,indent=2,ensure_ascii=False)+'\n',encoding='utf-8')
if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('catalogue',type=Path);p.add_argument('grades',type=Path);a=p.parse_args();apply(a.catalogue,a.grades)
