<?php
// Accept only the verified central identity supplied by the SSO/sync adapter.
function dune_ticket_all_departments($identity) {
 $ranks=$identity['ranks']??[$identity['role']??''];
 return (bool)array_intersect($ranks,['owners','network_admin','web_net_admin'])
  || (($identity['organisation']['mode']??'')==='active'
   && in_array('org_owner_ceo',$ranks,true)
   && in_array('web.tickets.admin',$identity['permissions']??[],true));
}
function dune_ticket_department_names($identity) {
 $nodes=$identity['permissions']??[];$admin=in_array('web.tickets.admin',$nodes,true);$wanted=[];
 foreach(['Support'=>'web.tickets.support','Ban appeals'=>'web.tickets.appeals','Forum support'=>'web.forum.moderate','Legal'=>'web.tickets.legal','Sales'=>'web.tickets.sales','Network staff'=>'web.tickets.network','Maintenance'=>'web.tickets.network','Dev team'=>'web.tickets.dev']as$name=>$node)
  if(($admin&&in_array($name,['Support','Ban appeals','Forum support'],true))||in_array($node,$nodes,true))$wanted[]=$name;
 return $wanted;
}
