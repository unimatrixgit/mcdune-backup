<?php
require __DIR__.'/../department-policy.php';
function check($condition) { if(!$condition)throw new RuntimeException('Department policy regression'); }
$owner=['ranks'=>['user','org_owner_ceo'],'organisation'=>['mode'=>'active'],'permissions'=>['web.tickets.staff','web.tickets.admin']];
check(dune_ticket_all_departments($owner));
check(!dune_ticket_all_departments(array_replace($owner,['permissions'=>['web.tickets.staff']])));
check(!dune_ticket_all_departments(array_replace($owner,['organisation'=>['mode'=>'inactive']])));
check(!dune_ticket_all_departments(array_replace($owner,['ranks'=>['org_executive']])));
foreach(['owners','network_admin','web_net_admin']as$rank)check(dune_ticket_all_departments(['ranks'=>[$rank]]));
check(dune_ticket_department_names(['permissions'=>['web.tickets.network']])===['Network staff','Maintenance']);
check(dune_ticket_department_names(['permissions'=>['web.tickets.dev']])===['Dev team']);
check(dune_ticket_department_names(['permissions'=>['web.tickets.support']])===['Support']);
check(dune_ticket_department_names(['permissions'=>['web.tickets.sales']])===['Sales']);
check(!in_array('Maintenance',dune_ticket_department_names($owner),true));
check(dune_ticket_department_names(['permissions'=>[]])===[]);
echo "Department policy tests passed.\n";
