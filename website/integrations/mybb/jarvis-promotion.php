<?php
// Private CLI adapter. Uses native MyBB handlers and a source-bound delivery map.
if(PHP_SAPI!=='cli'){http_response_code(404);exit;}
ini_set('display_errors','0');
try {
 $input=json_decode(stream_get_contents(STDIN,20001),true,24,JSON_THROW_ON_ERROR);
 if(!is_array($input)||!in_array($input['action']??'', ['provision','publish'],true))throw new Exception('Invalid action');
 define('IN_MYBB',1);define('NO_PLUGINS',1);define('MYBB_ROOT','/home/dunerealms/apps/integrations/mybb/');require MYBB_ROOT.'inc/init.php';
 $forum=$db->fetch_array($db->simple_select('forums','fid,type','fid=6'));
 if(!$forum||$forum['type']!=='f')throw new Exception('Starport forum unavailable');
 $db->write_query('CREATE TABLE IF NOT EXISTS '.TABLE_PREFIX.'dune_jarvis_identity(system_id CHAR(36) PRIMARY KEY,uid INT NOT NULL UNIQUE) ENGINE=InnoDB');
 $db->write_query('CREATE TABLE IF NOT EXISTS '.TABLE_PREFIX.'dune_jarvis_publications(job_id CHAR(36) PRIMARY KEY,listing_id CHAR(36) NOT NULL,tid INT NOT NULL DEFAULT 0,pid INT NOT NULL DEFAULT 0,revision_hash CHAR(64) NOT NULL DEFAULT \'\') ENGINE=InnoDB');
 $identity='9e88df39-c52e-423d-a883-b7115eef5031';
 $locked=$db->fetch_array($db->write_query("SELECT GET_LOCK('dune_jarvis_identity',10) acquired"));if((int)($locked['acquired']??0)!==1)throw new Exception('Busy');
 try {
  $map=$db->fetch_array($db->simple_select('dune_jarvis_identity','uid',"system_id='$identity'"));
  $user=$map?$db->fetch_array($db->simple_select('users','uid,username,usergroup','uid='.(int)$map['uid'])):$db->fetch_array($db->simple_select('users','uid,username,usergroup',"LOWER(username)='jarvis'"));
  if($user&&!$map){$verified=$db->table_exists('dune_accounts')?$db->fetch_array($db->simple_select('dune_accounts','uid',"website_id='$identity' AND uid=".(int)$user['uid'])):null;if(!$verified)throw new Exception('Jarvis identity collision');}
  if(!$user){require_once MYBB_ROOT.'inc/datahandlers/user.php';$handler=new UserDataHandler('insert');$password=bin2hex(random_bytes(12));$handler->set_data(['username'=>'Jarvis','password'=>$password,'password2'=>$password,'email'=>'jarvis@accounts.dunerealms.invalid','usergroup'=>2,'additionalgroups'=>'','displaygroup'=>0,'regdate'=>TIME_NOW,'timezone'=>0,'language'=>'','options'=>['receivepms'=>0,'allownotices'=>0,'emailnotify'=>0]]);if(!$handler->validate_user())throw new Exception('Jarvis account validation failed');$created=$handler->insert_user();$user=['uid'=>(int)$created['uid'],'username'=>'Jarvis','usergroup'=>2];}
  if(!$user||my_strtolower($user['username'])!=='jarvis'||(int)$user['usergroup']!==2)throw new Exception('Jarvis must remain a regular account');
  if(!$map)$db->insert_query('dune_jarvis_identity',['system_id'=>$identity,'uid'=>(int)$user['uid']]);
 } finally {$db->write_query("SELECT RELEASE_LOCK('dune_jarvis_identity')");}
 if($input['action']==='provision'){echo json_encode(['ok'=>true,'ready'=>true,'forumId'=>6]);exit;}
 foreach(['id','jobId'] as $key)if(!preg_match('/^[a-f0-9-]{36}$/i',$input[$key]??''))throw new Exception('Invalid reference');
 if(!preg_match('/^[a-f0-9]{64}$/',$input['revision']??'')||!in_array($input['status']??'', ['open','closed'],true)||!is_string($input['title']??null)||mb_strlen($input['title'])>100||!is_string($input['message']??null)||mb_strlen($input['message'])>2000)throw new Exception('Invalid publication');
 $url=parse_url($input['url']??'');if(($url['scheme']??'')!=='https'||($url['host']??'')!=='cp.dunerealms.com'||isset($url['user'])||isset($url['pass'])||isset($url['port']))throw new Exception('Invalid destination');
 $key=$db->escape_string($input['jobId']);$lock=$db->fetch_array($db->write_query("SELECT GET_LOCK('jarvis-promo:$key',10) acquired"));if((int)($lock['acquired']??0)!==1)throw new Exception('Busy');
 try {
  $record=$db->fetch_array($db->simple_select('dune_jarvis_publications','*',"job_id='$key'"));if($record&&$record['listing_id']!==$input['id'])throw new Exception('Source mismatch');
  $plain=static fn($value)=>str_replace(['[',']'],['&#91;','&#93;'],strip_tags((string)$value));
  $subject=($input['status']==='closed'?'[CLOSED] ':'').$plain($input['title']);$message='[b]'.$plain($input['owner']??'DuneRealms').'[/b]' . "\n\n".$plain($input['message'])."\n\n".'[url='.$input['url'].']View on DuneRealms[/url]' . "\n\n".'[size=x-small]J.A.R.V.I.S. reference: '.$input['jobId'].'[/size]';
  if(!$record){$db->insert_query('dune_jarvis_publications',['job_id'=>$key,'listing_id'=>$db->escape_string($input['id'])]);$record=['tid'=>0,'pid'=>0,'revision_hash'=>''];}
  if(!(int)$record['tid']){$found=$db->fetch_array($db->simple_select('posts','tid,pid','uid='.(int)$user['uid']." AND fid=6 AND message LIKE '%J.A.R.V.I.S. reference: $key%'",['limit'=>1]));if($found){$record['tid']=(int)$found['tid'];$record['pid']=(int)$found['pid'];}}
  require_once MYBB_ROOT.'inc/datahandlers/post.php';
  if(!(int)$record['tid']){if($input['status']==='closed')throw new Exception('No open publication');$handler=new PostDataHandler('insert');$handler->set_data(['fid'=>6,'subject'=>$subject,'message'=>$message,'uid'=>(int)$user['uid'],'username'=>'Jarvis','ipaddress'=>'127.0.0.1','dateline'=>TIME_NOW,'visible'=>1,'options'=>['signature'=>0,'disablesmilies'=>1,'subscriptionmethod'=>'']]);if(!$handler->validate_thread())throw new Exception('Thread validation failed');$created=$handler->insert_thread();$record['tid']=(int)$created['tid'];$record['pid']=(int)$created['pid'];}
  elseif($record['revision_hash']!==$input['revision']){$handler=new PostDataHandler('update');$handler->set_data(['pid'=>(int)$record['pid'],'tid'=>(int)$record['tid'],'fid'=>6,'subject'=>$subject,'message'=>$message,'uid'=>(int)$user['uid'],'edituid'=>(int)$user['uid'],'options'=>['signature'=>0,'disablesmilies'=>1]]);if(!$handler->validate_post())throw new Exception('Update validation failed');$handler->update_post();}
  $db->update_query('threads',['closed'=>$input['status']==='closed'?1:0],'tid='.(int)$record['tid'].' AND uid='.(int)$user['uid']);
  $db->update_query('dune_jarvis_publications',['tid'=>(int)$record['tid'],'pid'=>(int)$record['pid'],'revision_hash'=>$input['revision']],"job_id='$key'");
  echo json_encode(['ok'=>true,'threadId'=>(int)$record['tid'],'revision'=>$input['revision']]);
 }finally{$db->write_query("SELECT RELEASE_LOCK('jarvis-promo:$key')");}
}catch(Throwable $error){echo '{"ok":false,"message":"Starport forum delivery pending"}';exit(1);}
