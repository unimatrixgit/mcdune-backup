<?php
function dune_render_board_management(array $view): string {
    $h=fn($value)=>htmlspecialchars((string)$value,ENT_QUOTES|ENT_SUBSTITUTE,'UTF-8');
    $kind=$view['kind']==='company'?'Company':'Clan';$back='/forumdisplay.php?fid='.(int)$view['root'].'&amp;dune_embed=1';
    $options='';$list='';
    foreach($view['parents'] as $forum){
        $name=html_entity_decode($forum['name'],ENT_QUOTES|ENT_HTML5,'UTF-8');
        $options.='<option value="'.(int)$forum['fid'].'"'.((int)$view['parent']===(int)$forum['fid']?' selected':'').'>'.$h($name).'</option>';
        $list.='<li><span>'.$h($name).'</span><small>'.($forum['type']==='c'?'Category':'Forum').'</small></li>';
    }
    $error=$view['error']!==''?'<div class="board-form-alert" role="alert">'.$h($view['error']).'</div>':'';
    $type=$view['type']==='c'?'c':'f';
    return '<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Manage your board</title><link rel="stylesheet" href="/dune-theme.css"></head><body class="dune-forum">'
      .'<section class="system-board-toolbar" data-system-board-toolbar><div><strong>Board administration</strong><small>'.$kind.' workspace</small></div><nav><a href="'.$back.'">Back to board</a><a data-system-board-external href="https://forums.dunerealms.com/forumdisplay.php?fid='.(int)$view['root'].'" target="_blank" rel="noopener">Open in Boards ↗</a></nav></section>'
      .'<main class="board-management"><header class="board-management-hero"><img src="https://www.dunerealms.com/assets/nav-boards-v2.webp" width="72" height="72" alt=""><div><small>YOUR ORGANISATION · YOUR CONVERSATIONS</small><h1>Manage your board</h1><p>Create a space for your people. Access and moderation follow your organisation.</p></div></header>'
      .'<div class="board-management-grid"><section class="board-management-card"><h2>Create a new space</h2><p class="board-form-intro">Choose its place, type and name.</p>'.$error
      .'<form method="post" class="board-management-form"><input type="hidden" name="my_post_key" value="'.$h($view['postKey']).'"><input type="hidden" name="kind" value="'.$h($view['kind']).'"><input type="hidden" name="organisation" value="'.$h($view['organisation']).'">'
      .'<div class="board-form-fields"><label for="board-parent">Parent board<select id="board-parent" name="parent" required aria-describedby="board-parent-help">'.$options.'</select><small id="board-parent-help">The space will appear inside this board or category.</small></label>'
      .'<label for="board-type">Space type<select id="board-type" name="forum_type" required><option value="f"'.($type==='f'?' selected':'').'>Discussion forum</option><option value="c"'.($type==='c'?' selected':'').'>Category</option></select><small>Start conversations, or group related forums.</small></label>'
      .'<label for="board-name" class="board-form-full">Name<input id="board-name" name="name" maxlength="70" required value="'.$h($view['name']).'" placeholder="'.($kind==='Clan'?'House council':'Trade desk').'" aria-describedby="board-name-help"><small id="board-name-help">A clear name, up to 70 characters.</small></label></div>'
      .'<div class="board-form-actions"><button type="submit" class="board-form-primary">Create board</button><a href="'.$back.'" class="board-form-cancel">Cancel</a></div></form></section>'
      .'<aside class="board-management-guide"><section class="board-management-card"><h2>Choose the right space</h2><div class="board-space-tip"><strong>Discussion forum</strong><p>A place for topics, replies and shared decisions.</p></div><div class="board-space-tip"><strong>Category</strong><p>A section that groups related forums together.</p></div></section><section class="board-management-card"><h2>Your board structure</h2><ul class="board-management-tree">'.$list.'</ul><p class="board-inherited-note">Member access and leadership moderation are inherited automatically.</p></section></aside></div></main></body></html>';
}
