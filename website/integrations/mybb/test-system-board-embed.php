<?php
// Isolated output checks: no native database or production sessions.
require __DIR__.'/system-board-policy.php';
require __DIR__.'/system-board-embed.php';
function dune_system_board_registry(){return ['clan:ours'=>['fid'=>12]];}
function my_setcookie($key,$value){$GLOBALS['cookies_written'][$key]=$value;}
class BoardFixtureDatabase {
 function table_exists($name){return true;}
 function simple_select($table,...$unused){return (object)['rows'=>$table==='forums'?[['fid'=>12,'pid'=>0],['fid'=>13,'pid'=>12]]:[['fid'=>50]],'index'=>0];}
 function fetch_array($query){return $query->rows[$query->index++]??false;}
}
$db=new BoardFixtureDatabase();
function check_embed($ok,$message){if(!$ok)throw new RuntimeException($message);}
$original='<!doctype html><html><head></head><body class="dune-forum"><main>Thread content</main></body></html>';
$_GET=[];$html=$original;dune_system_board_embed($html);check_embed($html===$original,'Public forum output was changed');
$_GET=['fid'=>'13','dune_embed'=>'1'];$_SERVER['REQUEST_URI']='/forumdisplay.php?fid=13&dune_embed=1';
$GLOBALS['dune_system_board_identity']=['systemBoards'=>['organisations'=>[['kind'=>'clan','id'=>'ours','manage'=>true]]]];
$html=$original;dune_system_board_embed($html);
check_embed(str_contains($html,'class="dune-board-embedded dune-forum"'),'Embedded body scope missing');
check_embed(str_contains($html,'/system-board.css?v=dev2'),'Embedded stylesheet missing');
check_embed(str_contains($html,'>Manage board</a>'),'Own-subtree management link missing');
check_embed(str_contains($html,'href="https://forums.dunerealms.com/forumdisplay.php?fid=13"'),'External link did not leave the compact view');
check_embed(str_contains($html,'data-system-board-external'),'Full forum link can be overwritten by embedded navigation');
$_GET['fid']='99';$html=$original;dune_system_board_embed($html);check_embed(!str_contains($html,'>Manage board</a>'),'Management link escaped own subtree');
$mybb=(object)['cookies'=>[]];$collapse=['cat_4'];$collapsed=$collapsedimg=$collapsedthead=[];$cookies_written=[];
dune_system_board_default_collapse();
check_embed($collapsed['cat_50_e']==='display: none;'&&$collapsedimg['cat_50']==='_collapsed','Native initial collapsed state missing');
check_embed($cookies_written['collapsed']==='cat_4|cat_50','Existing native collapse preferences were overwritten');
$mybb->cookies['dune_system_board_default']='1';$cookies_written=[];dune_system_board_default_collapse();check_embed($cookies_written===[],'Native expander preference was reset');
require __DIR__.'/system-board-manage-view.php';
$manage=dune_render_board_management(['kind'=>'clan','organisation'=>'ours','root'=>12,'parents'=>[['fid'=>12,'name'=>'House council','type'=>'f'],['fid'=>13,'name'=>'Planning & Treasury','type'=>'c']],'postKey'=>'preview-only-not-a-session-key','parent'=>12,'name'=>'','type'=>'f','error'=>'']);
$_GET=['kind'=>'clan','organisation'=>'ours','dune_embed'=>'1'];$_SERVER['REQUEST_URI']='/system-board-manage.php?kind=clan&organisation=ours&dune_embed=1';
dune_system_board_embed($manage);
check_embed(substr_count($manage,'class="system-board-toolbar"')===1,'Management toolbar was duplicated');
foreach(['my_post_key','organisation','kind','parent','forum_type','name'] as $field)check_embed(str_contains($manage,'name="'.$field.'"'),'Native management field missing: '.$field);
check_embed(str_contains($manage,'Planning &amp; Treasury'),'Board name was not escaped');
$unsafe=dune_render_board_management(['kind'=>'clan','organisation'=>'ours','root'=>12,'parents'=>[],'postKey'=>'key','parent'=>12,'name'=>'"><script>unsafe</script>','type'=>'c','error'=>'<b>Untrusted error</b>']);
check_embed(!str_contains($unsafe,'<script>unsafe</script>')&&!str_contains($unsafe,'<b>Untrusted error</b>'),'Form or error content was rendered as HTML');
if(in_array('--render',$argv??[],true))echo $manage;
else echo "System board embed and management checks passed\n";
