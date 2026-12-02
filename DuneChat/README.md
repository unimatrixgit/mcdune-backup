# DuneChat

DuneChat formats public Minecraft chat and provides local private channels.

| Command | Action |
|---|---|
| /cc [message] | Toggle clan chat or send one message |
| /coc [message] | Toggle company chat or send one message |
| /sc [message] | Toggle staff chat or send one message |
| /g | Return to public chat |
| /chatspy | Toggle clan and company visibility with the explicit spy permission |

Public prefixes use the existing JARVIS House briefing. Private clan and company delivery requires matching organisation UUIDs and current, explicit membership in the authenticated organisation roster. Public display labels grant no chat access. Staff commands require dunechat.staff. Chat spy requires dunechat.spy.

The plugin uses Paper's chat pipeline so menu prompts and existing chat cancellation handlers retain precedence. DiscordSRV keeps its public route. The privacy hook suppresses private messages before Discord forwarding. Deploy with DiscordSRV configured to use modern Paper events and respect event cancellation, including menu prompt input. Private console logging defaults off.

Build with gradle -p DuneChat test jar. The release artifact contains DuneChat.jar. Existing GUI and JARVIS archives are retained.
