// Proposed office powers. Catalogue entries do not confer authority.
export const POLICY_OFFICES=Object.freeze([
 {
  "id": "emperor",
  "label": "Emperor",
  "art": "seals/emperor-v1.png",
  "actions": [
   {
    "id": "emperor-1",
    "category": "economic",
    "kind": "Decision",
    "title": "Imperial Tariff",
    "effect": "Add capped Exchange charges by item/category; credit Imperial Treasury."
   },
   {
    "id": "emperor-2",
    "category": "economic",
    "kind": "Decision",
    "title": "Declare Contraband",
    "effect": "Ban named goods from legal listings/purchases empire-wide, without deleting possession."
   },
   {
    "id": "emperor-3",
    "category": "economic",
    "kind": "Decision",
    "title": "Imperial Asset Freeze",
    "effect": "Block outgoing payments/withdrawals for named clan/House/world/company entity accounts."
   },
   {
    "id": "emperor-4",
    "category": "economic",
    "kind": "Decision",
    "title": "Commercial Embargo",
    "effect": "Block named entity from legal Exchange buying/selling."
   },
   {
    "id": "emperor-5",
    "category": "political",
    "kind": "Decision",
    "title": "Suspend Arms and Kit Sales",
    "effect": "Block new purchases of selected kits/sellers temporarily; paid receipts remain valid."
   },
   {
    "id": "emperor-6",
    "category": "political",
    "kind": "Decision",
    "title": "Imperial Travel Interdict",
    "effect": "Restrict specified interworld routes through game/proxy enforcement."
   },
   {
    "id": "emperor-7",
    "category": "political",
    "kind": "Decision",
    "title": "Grant Resource Monopoly",
    "effect": "Appoint/replace legal spice/water trading House, extending existing appointments."
   },
   {
    "id": "emperor-8",
    "category": "communal",
    "kind": "Decision",
    "title": "Emergency Exemption",
    "effect": "Permit specified relief goods, suppliers or journeys through restrictions."
   },
   {
    "id": "emperor-9",
    "category": "political",
    "kind": "Decision",
    "title": "Sanction a House War",
    "effect": "Recognise a House/world conflict with objectives and preparation."
   },
   {
    "id": "emperor-10",
    "category": "political",
    "kind": "Decision",
    "title": "Demand Imperial Ceasefire",
    "effect": "Issue ultimatum; refusal enables defined sanctions; compulsory power requires constitution."
   },
   {
    "id": "emperor-11",
    "category": "economic",
    "kind": "Decision",
    "title": "Wartime Sanctions",
    "effect": "Apply targeted freezes, embargoes or kit restrictions to belligerents."
   },
   {
    "id": "emperor-12",
    "category": "communal",
    "kind": "Decision",
    "title": "Protected World",
    "effect": "Designate agreed neutral ground, enforced through explicit war rules."
   }
  ]
 },
 {
  "id": "house",
  "label": "House Leaders / Landsraad",
  "art": "seals/office-landsraad.png",
  "actions": [
   {
    "id": "house-1",
    "category": "economic",
    "kind": "Decision",
    "title": "World Import Duty",
    "effect": "Tax qualifying purchases from another origin into own jurisdiction."
   },
   {
    "id": "house-2",
    "category": "economic",
    "kind": "Decision",
    "title": "Local Contraband Order",
    "effect": "Ban specified legal imports/exports within own jurisdiction."
   },
   {
    "id": "house-3",
    "category": "economic",
    "kind": "Decision",
    "title": "World Export Embargo",
    "effect": "Stop selected local-origin exports while allowing domestic trade."
   },
   {
    "id": "house-4",
    "category": "economic",
    "kind": "Decision",
    "title": "Freeze Local Corporate Assets",
    "effect": "Target locally registered company accounts under defined authority."
   },
   {
    "id": "house-5",
    "category": "economic",
    "kind": "Decision",
    "title": "Suspend Local Trading Licence",
    "effect": "Temporarily exclude a local company from legal Exchange."
   },
   {
    "id": "house-6",
    "category": "political",
    "kind": "Decision",
    "title": "Close World Entry",
    "effect": "Block ordinary arrivals; departure/exemptions explicitly defined."
   },
   {
    "id": "house-7",
    "category": "political",
    "kind": "Decision",
    "title": "Restrict Military Kit Sales",
    "effect": "Restrict new designated kit sales in jurisdiction."
   },
   {
    "id": "house-8",
    "category": "communal",
    "kind": "Decision",
    "title": "Essential Supplies Exemption",
    "effect": "Exempt necessities from own tariffs/bans temporarily."
   },
   {
    "id": "house-9",
    "category": "political",
    "kind": "Decision",
    "title": "Declare House War",
    "effect": "Publish target, objective and notice period."
   },
   {
    "id": "house-10",
    "category": "political",
    "kind": "Decision",
    "title": "Encourage Clan Hostilities",
    "effect": "Offer funded support; clan independently accepts and declares."
   },
   {
    "id": "house-11",
    "category": "political",
    "kind": "Decision",
    "title": "Military Alliance",
    "effect": "Invite another House to join a conflict voluntarily."
   },
   {
    "id": "house-12",
    "category": "political",
    "kind": "Decision",
    "title": "Offer Peace / Ceasefire",
    "effect": "Propose explicit temporary truce or final settlement."
   }
  ]
 },
 {
  "id": "bene",
  "label": "Veiled Concord",
  "art": "seals/office-landsraad.png",
  "actions": [
   {
    "id": "bene-1",
    "category": "economic",
    "kind": "Decision",
    "title": "Financial Investigation",
    "effect": "Restricted scoped view of recorded organisational transactions."
   },
   {
    "id": "bene-2",
    "category": "economic",
    "kind": "Decision",
    "title": "Preservation Hold",
    "effect": "Request short asset hold requiring independent authorised confirmation."
   },
   {
    "id": "bene-3",
    "category": "economic",
    "kind": "Decision",
    "title": "Investigate Sanctions Evasion",
    "effect": "Examine recorded legal trades; do not pretend physical cash is visible."
   },
   {
    "id": "bene-4",
    "category": "political",
    "kind": "Decision",
    "title": "Inspection Warrant",
    "effect": "Authorise limited contraband checkpoint operation; inspection system is new work."
   },
   {
    "id": "bene-5",
    "category": "political",
    "kind": "Decision",
    "title": "Expose Covert Operation",
    "effect": "Investigate scheme sponsor using genuine evidence records."
   },
   {
    "id": "bene-6",
    "category": "political",
    "kind": "Decision",
    "title": "Protect Institution",
    "effect": "Temporary counterintelligence for named organisation/institution."
   },
   {
    "id": "bene-7",
    "category": "political",
    "kind": "Decision",
    "title": "Review Emergency Sanction",
    "effect": "Trigger review; repeal belongs to designated deciding authority."
   },
   {
    "id": "bene-8",
    "category": "communal",
    "kind": "Decision",
    "title": "Humanitarian Passage Petition",
    "effect": "Seek beneficiary-specific exceptions from responsible authority."
   },
   {
    "id": "bene-9",
    "category": "political",
    "kind": "Decision",
    "title": "Peace Conference",
    "effect": "Negotiate ceasefire, reparations, restrictions and guarantees."
   },
   {
    "id": "bene-10",
    "category": "political",
    "kind": "Scheme",
    "title": "Incite Clan Rivalry",
    "effect": "Secretly sponsor a conflict proposal; never force a clan to fight."
   },
   {
    "id": "bene-11",
    "category": "political",
    "kind": "Scheme",
    "title": "Expose War Sponsor",
    "effect": "Investigate and disclose verified covert funding evidence."
   },
   {
    "id": "bene-12",
    "category": "communal",
    "kind": "Decision",
    "title": "Humanitarian Truce",
    "effect": "Seek agreement for relief/evacuation protection."
   }
  ]
 },
 {
  "id": "guild",
  "label": "Spacing Guild",
  "art": "seals/office-guild_staff.png",
  "actions": [
   {
    "id": "guild-1",
    "category": "economic",
    "kind": "Decision",
    "title": "Route Surcharge",
    "effect": "Temporarily increase specified Guild fare."
   },
   {
    "id": "guild-2",
    "category": "economic",
    "kind": "Decision",
    "title": "Preferential Passage",
    "effect": "Accepted fare concessions for named organisations."
   },
   {
    "id": "guild-3",
    "category": "economic",
    "kind": "Decision",
    "title": "Carrier Embargo",
    "effect": "Deny Guild transport to named organisation members."
   },
   {
    "id": "guild-4",
    "category": "political",
    "kind": "Decision",
    "title": "Close Route",
    "effect": "Close a specified pair of world connections."
   },
   {
    "id": "guild-5",
    "category": "political",
    "kind": "Decision",
    "title": "Isolate World",
    "effect": "Suspend normal arrivals/departures with emergency exceptions."
   },
   {
    "id": "guild-6",
    "category": "political",
    "kind": "Decision",
    "title": "Permit-Only Passage",
    "effect": "Require active permit for chosen route/world."
   },
   {
    "id": "guild-7",
    "category": "political",
    "kind": "Decision",
    "title": "Revoke Passage Privileges",
    "effect": "Suspend special concessions, not personal identity."
   },
   {
    "id": "guild-8",
    "category": "communal",
    "kind": "Decision",
    "title": "Evacuation Corridor",
    "effect": "Allow one-way departures during restrictions."
   },
   {
    "id": "guild-9",
    "category": "economic",
    "kind": "Decision",
    "title": "Wartime Blockade",
    "effect": "Close specified routes to belligerents."
   },
   {
    "id": "guild-10",
    "category": "political",
    "kind": "Decision",
    "title": "Military Passage",
    "effect": "Permit named forces on routes; destination sovereignty still checked."
   },
   {
    "id": "guild-11",
    "category": "communal",
    "kind": "Decision",
    "title": "Neutral Evacuation Routes",
    "effect": "Protected civilian journeys in conflict."
   },
   {
    "id": "guild-12",
    "category": "economic",
    "kind": "Decision",
    "title": "Peace Concessions",
    "effect": "Offer fare reductions conditional on accepted ceasefire."
   }
  ]
 },
 {
  "id": "clan-delegate",
  "label": "Clan Delegate",
  "art": "nav-clan-v2.webp",
  "actions": [
   {
    "id": "clan-delegate-1",
    "category": "economic",
    "kind": "Decision",
    "title": "Clan Trade Pact",
    "effect": "Participating-clan concessions; taxing office confirms exemptions."
   },
   {
    "id": "clan-delegate-2",
    "category": "economic",
    "kind": "Decision",
    "title": "Collective Procurement Embargo",
    "effect": "Restrict participating official procurement, not involuntary personal trading."
   },
   {
    "id": "clan-delegate-3",
    "category": "economic",
    "kind": "Decision",
    "title": "Clan Treasury Safeguard",
    "effect": "Short hold for authenticated leadership dispute with independent approval."
   },
   {
    "id": "clan-delegate-4",
    "category": "economic",
    "kind": "Decision",
    "title": "Suspend Collective Funding",
    "effect": "Stop future discretionary programme payments; preserve completed obligations."
   },
   {
    "id": "clan-delegate-5",
    "category": "political",
    "kind": "Decision",
    "title": "Clan Sanctions Motion",
    "effect": "Clan ballot requesting council sanction."
   },
   {
    "id": "clan-delegate-6",
    "category": "political",
    "kind": "Decision",
    "title": "Withdraw Shared Kit Sales",
    "effect": "Pause programme-owned kit sales only."
   },
   {
    "id": "clan-delegate-7",
    "category": "communal",
    "kind": "Decision",
    "title": "Emergency Supply Compact",
    "effect": "Pool committed funds for permitted relief supplies."
   },
   {
    "id": "clan-delegate-8",
    "category": "communal",
    "kind": "Decision",
    "title": "Sponsor Relief Passage",
    "effect": "Fund Guild permits/evacuation for eligible members."
   },
   {
    "id": "clan-delegate-9",
    "category": "political",
    "kind": "Decision",
    "title": "Recognise Clan Feud",
    "effect": "Register valid clan war and objectives."
   },
   {
    "id": "clan-delegate-10",
    "category": "political",
    "kind": "Decision",
    "title": "Rally Clan Coalition",
    "effect": "Invite clan leaders to accept participation."
   },
   {
    "id": "clan-delegate-11",
    "category": "political",
    "kind": "Decision",
    "title": "Broker Clan Ceasefire",
    "effect": "Present truce for belligerents to accept."
   },
   {
    "id": "clan-delegate-12",
    "category": "communal",
    "kind": "Decision",
    "title": "Peace Assembly",
    "effect": "Negotiate settlement and reconstruction."
   }
  ]
 }
]);
export const POLICY_CATEGORIES=Object.freeze([["economic","Economic"],["political","Political"],["communal","Communal"]]);
