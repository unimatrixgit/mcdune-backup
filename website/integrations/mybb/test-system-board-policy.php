<?php
require __DIR__.'/system-board-policy.php';
function check($condition, $message) { if (!$condition) throw new RuntimeException($message); }
$boards = [
 'clan:ours' => ['member_gid'=>20, 'leader_gid'=>21],
 'clan:other' => ['member_gid'=>22, 'leader_gid'=>23],
 'company:ours' => ['member_gid'=>24, 'leader_gid'=>25]
];
$member = ['version'=>1, 'organisations'=>[['kind'=>'clan', 'id'=>'ours', 'read'=>true, 'post'=>true, 'manage'=>false]]];
check(dune_board_managed_groups($member, $boards) === [20], 'Member gained unrelated or leader groups');
$leader = $member; $leader['organisations'][0]['manage'] = true;
check(dune_board_managed_groups($leader, $boards) === [20,21], 'Owner did not receive local group');
$inspect = ['version'=>1, 'organisations'=>[], 'inspectAll'=>true];
check(dune_board_managed_groups($inspect, $boards) === [20,22,24], 'Inspection granted management');
check(dune_board_additional_groups('8,20,21,6', [20,21,22,23,24,25], []) === '6,8', 'Revocation removed political/staff groups or kept stale memberships');
check(dune_board_additional_groups('8,20,21', [20,21,22,23,24,25], [22]) === '8,22', 'Membership replacement failed');
check(dune_board_private_permissions(['pid','fid','gid','canview','cansearch','canpostthreads','candeleteposts'], false) === ['canview'=>0,'cansearch'=>0,'canpostthreads'=>0,'candeleteposts'=>0], 'Private permissions were not denied');
check(dune_board_private_permissions(['canview','cansearch','candeleteposts'], true) === ['canview'=>1,'cansearch'=>1,'candeleteposts'=>0], 'Membership granted deletion');
check(dune_board_descendant(12, 10, [12=>11,11=>10,10=>0]), 'Own descendant rejected');
check(!dune_board_descendant(12, 20, [12=>11,11=>10,10=>0]), 'Other subtree permitted');
check(!dune_board_descendant(12, 20, [12=>11,11=>12]), 'Cycle permitted');
try { dune_board_managed_groups([], $boards); throw new RuntimeException('Missing projection was accepted'); }
catch (RuntimeException $e) { check($e->getMessage() === 'Forum membership projection unavailable', 'Wrong failure'); }
echo "System board policy: 11 checks passed\n";
