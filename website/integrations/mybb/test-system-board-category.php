<?php
define('IN_MYBB',1);
class CategoryFixturePlugins {function add_hook(...$unused){}}
$plugins=new CategoryFixturePlugins();
require __DIR__.'/inc/plugins/dune_sections.php';
class CategoryFixtureCache {function read($key){return [
 1=>['fid'=>1,'pid'=>0,'parentlist'=>'1','active'=>1,'disporder'=>1,'type'=>'c','name'=>'Community','description'=>''],
 2=>['fid'=>2,'pid'=>1,'parentlist'=>'1,2','active'=>1,'disporder'=>1,'type'=>'f','name'=>'Lounge','description'=>''],
 50=>['fid'=>50,'pid'=>0,'parentlist'=>'50','active'=>1,'disporder'=>1000,'type'=>'c','name'=>'System Boards','description'=>''],
 51=>['fid'=>51,'pid'=>50,'parentlist'=>'50,51','active'=>1,'disporder'=>1,'type'=>'c','name'=>'Clan Boards','description'=>''],
 52=>['fid'=>52,'pid'=>51,'parentlist'=>'50,51,52','active'=>1,'disporder'=>1,'type'=>'f','name'=>'Allowed House','description'=>''],
 99=>['fid'=>99,'pid'=>51,'parentlist'=>'50,51,99','active'=>1,'disporder'=>1,'type'=>'f','name'=>'Hidden House','description'=>'']
 ];}}
class CategoryFixtureDatabase {function table_exists($table){return true;}function simple_select(...$unused){return [];}function fetch_array($query){return ['fid'=>50];}}
function forum_permissions($fid){return ['canview'=>$fid!==99];}
function forum_password_validated(...$unused){return true;}
function get_forum_link($fid){return 'forumdisplay.php?fid='.$fid;}
function build_forumbits(...$unused){return ['forum_list'=>'<tr><td>Visible native rows</td></tr>'];}
$cache=new CategoryFixtureCache();$db=new CategoryFixtureDatabase();$theme=['imgdir'=>'images'];$mybb=(object)['settings'=>['dune_sections_enabled'=>1,'hideprivateforums'=>0]];$fcache=[];
$collapsed=['cat_50_e'=>'display: none;'];$collapsedimg=['cat_50'=>'_collapsed'];$collapsedthead=['cat_50'=>' thead_collapsed'];$forums='';
dune_sections_index();
foreach(['id="cat_50_img"','class="expander"','id="cat_50_e" style="display: none;"','images/collapse_collapsed.png'] as $expected)if(!str_contains($forums,$expected))throw new RuntimeException('Missing native collapse markup: '.$expected);
if(str_contains($forums,'cat_1_img'))throw new RuntimeException('Unrelated category controls changed');
if(str_contains($forums,'Hidden House'))throw new RuntimeException('Hidden forum exposed');
echo "System Boards native category control checks passed\n";
