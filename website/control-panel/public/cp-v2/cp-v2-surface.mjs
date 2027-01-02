export const clanWorkspaces=new Set(['clan','quests','kits','events']);
export function workspacesForSurface(workspaces,clanSurface){return workspaces.filter(w=>w.id!=='politics'&&(['quests','events'].includes(w.id)||clanSurface===clanWorkspaces.has(w.id)));}
