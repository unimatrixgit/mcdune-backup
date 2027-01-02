// Canonical execution requirements resolved from the QST definition, never from
// UI wording, completion status or the currently available verification reader.
const websiteOnly=new Set(['profile','forum-registration','forum-contributions','political-interface','civic-activity','civic-ballot-equivalent','civic-additional','kit-design','kit-publication','eligible-kit-sales']);
export function questRequirements(metric){return Object.freeze({website:true,minecraft:!websiteOnly.has(metric)});}
export function questChannel(requirements){return requirements?.website===true&&requirements.minecraft===false?'website':'shared';}
export function questArtwork(channel){return channel==='website'?'political-imperial-chamber-v1.png':'progression/field-mission-v1.webp';}
