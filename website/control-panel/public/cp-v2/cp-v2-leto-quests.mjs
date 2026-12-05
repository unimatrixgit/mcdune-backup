// The Search for Leto II. DATA ONLY: not registered in any branch list until the owner approves
// (see docs/SEARCH-FOR-LETO-II.md, section "Activation"). amountMinor is DM in minor units (100 = 1 DM) and needs an
// owner-approved funded reward config; itemReward ids are cosmetic template keys, delivered by a claim path that does not exist yet.
const rows=[
 {
  "id": "POL-LETO-WHISPER",
  "title": "A Whisper at Vaerkring",
  "objective": "Find Ishaq the Fedaykin runner in the Guild lobby and hear why the twins' guardians are asking questions.",
  "metric": "leto-contact-runner",
  "target": 1,
  "requires": [],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 150,
  "amountMinor": 15000,
  "npcRole": "leto_runner",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "lobby",
    "dimension": "NORMAL",
    "world": "Vaerkring"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "Word moves faster than water in the Guild lobby. A runner of the Fedaykin is looking for someone who can walk the worlds without drawing a Navigator's eye.",
   "context": "Find Ishaq the Fedaykin runner in the Guild lobby and hear why the twins' guardians are asking questions.",
   "turnIn": "Stilgar's people have lost the trail of Leto, son of Muad'Dib. Start where the trail began: Sietch Tabr."
  },
  "itemReward": "leto/sietch-map-roll"
 },
 {
  "id": "POL-LETO-TABR",
  "title": "Home of the Twins",
  "objective": "Reach Sietch Tabr in Arrakduin and speak with the Sietch Steward.",
  "metric": "leto-contact-steward",
  "target": 1,
  "requires": [
   "POL-LETO-WHISPER"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 200,
  "amountMinor": 15000,
  "npcRole": "leto_steward",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "arrakis",
    "dimension": "NORMAL",
    "world": "Arrakduin"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "Sietch Tabr is where Leto and Ghanima were born and raised among the Fremen. The Steward says the boy walked out of the sietch and has not been seen.",
   "context": "Reach Sietch Tabr in Arrakduin and speak with the Sietch Steward.",
   "turnIn": "The Steward gives you a water ring: proof that Tabr vouches for you."
  },
  "itemReward": "leto/tabr-water-ring"
 },
 {
  "id": "POL-LETO-WATER",
  "title": "The Price of Water",
  "objective": "Gather 12 water bottles on Arrakis and deliver them to the Keeper of the Water Basin; the sietch owes a water debt to whoever helps it.",
  "metric": "leto-gather-water",
  "target": 12,
  "requires": [
   "POL-LETO-TABR"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 250,
  "amountMinor": 20000,
  "npcRole": "leto_waterkeeper",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "arrakis",
    "dimension": "NORMAL",
    "world": "Arrakduin"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "No Fremen speaks freely until water is settled. The Keeper counts every drop in the basin.",
   "context": "Gather 12 water bottles on Arrakis and deliver them to the Keeper of the Water Basin; the sietch owes a water debt to whoever helps it.",
   "turnIn": "The debt is paid. The Keeper points you to the old rumours of Jacurutu, the forbidden sietch."
  },
  "itemReward": null
 },
 {
  "id": "POL-LETO-JACURUTU",
  "title": "Where the Worms Sleep",
  "objective": "Harvest 16 raw spice in the open sand and bring it to the Ecologist; the spice trance is needed to read what the desert remembers.",
  "metric": "leto-gather-spice",
  "target": 16,
  "requires": [
   "POL-LETO-WATER"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 300,
  "amountMinor": 25000,
  "npcRole": "leto_ecologist",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "arrakis",
    "dimension": "NORMAL",
    "world": "Arrakduin"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "Chani's old laboratory still studies the sand. The Ecologist believes the boy's tracks end near a sandtrout nursery.",
   "context": "Harvest 16 raw spice in the open sand and bring it to the Ecologist; the spice trance is needed to read what the desert remembers.",
   "turnIn": "The Ecologist presses a sandtrout token into your hand: living proof the sand-trail is real."
  },
  "itemReward": "leto/sandtrout-token"
 },
 {
  "id": "POL-LETO-CALADAN",
  "title": "The Sea Remembers",
  "objective": "Travel to Caladan and find the House Archivist. Atreides records may name where a hidden heir would go.",
  "metric": "leto-contact-archivist",
  "target": 1,
  "requires": [
   "POL-LETO-JACURUTU"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 350,
  "amountMinor": 25000,
  "npcRole": "leto_archivist",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "caladan",
    "dimension": "NORMAL",
    "world": "Kaladam"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "On Caladan the Atreides line is written in stone and salt. The Archivist keeps what the sea has not taken.",
   "context": "Travel to Caladan and find the House Archivist. Atreides records may name where a hidden heir would go.",
   "turnIn": "Records confirm Leto had Atreides contacts beyond Arrakis. The thread leads to the Harkonnen pits."
  },
  "itemReward": null
 },
 {
  "id": "POL-LETO-KELP",
  "title": "Salt and Rope",
  "objective": "Gather 32 kelp on Caladan; the Archivist trades records for honest work.",
  "metric": "leto-gather-kelp",
  "target": 32,
  "requires": [
   "POL-LETO-CALADAN"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 350,
  "amountMinor": 25000,
  "npcRole": "leto_archivist",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "caladan",
    "dimension": "NORMAL",
    "world": "Kaladam"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "The Archivist will not part with the sealed ledger until a fisher's debt is cleared.",
   "context": "Gather 32 kelp on Caladan; the Archivist trades records for honest work.",
   "turnIn": "The ledger is yours: it names a man who survived the pits of Giedi Prime."
  },
  "itemReward": null
 },
 {
  "id": "POL-LETO-PITS",
  "title": "Chains of Giedi Prime",
  "objective": "Slip into Giedi Prime and find the Pit Informer. A former pit slave knows the Harkonnen cells.",
  "metric": "leto-contact-informer",
  "target": 1,
  "requires": [
   "POL-LETO-KELP"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 450,
  "amountMinor": 30000,
  "npcRole": "leto_informer",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "giedi-prime",
    "dimension": "NORMAL",
    "world": "Giedermark"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "Giedi Prime remembers its slaves. The Informer speaks only to those who show the ledger's mark.",
   "context": "Slip into Giedi Prime and find the Pit Informer. A former pit slave knows the Harkonnen cells.",
   "turnIn": "The Informer confirms Tleilaxu agents passed through, carrying something that smells of spice and iron."
  },
  "itemReward": "leto/spice-vision-vial"
 },
 {
  "id": "POL-LETO-FURNACE",
  "title": "Out of the Furnace",
  "objective": "Enter Giedermark's Nether and obtain 6 ancient debris. The Informer needs it to bribe a Harkonnen quartermaster.",
  "metric": "leto-gather-debris",
  "target": 6,
  "requires": [
   "POL-LETO-PITS"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 500,
  "amountMinor": 35000,
  "npcRole": "leto_informer",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "giedi-prime",
    "dimension": "NETHER",
    "world": "Giedermark Nether"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "The Harkonnen deep forges burn hotter than any desert. The quartermaster wants metal that cannot be traced.",
   "context": "Enter Giedermark's Nether and obtain 6 ancient debris. The Informer needs it to bribe a Harkonnen quartermaster.",
   "turnIn": "The quartermaster hands over a travel pass for the Imperial court."
  },
  "itemReward": "leto/tabr-fedaykin-knife"
 },
 {
  "id": "POL-LETO-COURT",
  "title": "Veils at Kaitain",
  "objective": "Travel to Kaitain and find the Court Archivist at the Imperial palace. Someone at court sold the twins' movements.",
  "metric": "leto-contact-courtier",
  "target": 1,
  "requires": [
   "POL-LETO-FURNACE"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 500,
  "amountMinor": 30000,
  "npcRole": "leto_courtier",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "kaitain",
    "dimension": "NORMAL",
    "world": "Kaiterhof"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "The Corrino court wears its secrets in silk. The Archivist remembers who bribed whom.",
   "context": "Travel to Kaitain and find the Court Archivist at the Imperial palace. Someone at court sold the twins' movements.",
   "turnIn": "The Archivist names the intermediary: a Guild fixer working for the Tleilaxu."
  },
  "itemReward": "leto/tabr-stillsuit-cowl"
 },
 {
  "id": "POL-LETO-IRON",
  "title": "Imperial Ledgers",
  "objective": "Smelt 16 iron ingots on Kaitain to pay for a bribe on your own account.",
  "metric": "leto-gather-iron",
  "target": 16,
  "requires": [
   "POL-LETO-COURT"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 550,
  "amountMinor": 30000,
  "npcRole": "leto_courtier",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "kaitain",
    "dimension": "NORMAL",
    "world": "Kaiterhof"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "Nothing at court is free, not even silence.",
   "context": "Smelt 16 iron ingots on Kaitain to pay for a bribe on your own account.",
   "turnIn": "The fixer's last known meeting place is on Ordos."
  },
  "itemReward": null
 },
 {
  "id": "POL-LETO-ORDOS",
  "title": "Cold Hands on Ordos",
  "objective": "Reach Sigmadraken IV and obtain 2 diamonds to buy the fixer's ledger.",
  "metric": "leto-gather-diamond",
  "target": 2,
  "requires": [
   "POL-LETO-IRON"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 600,
  "amountMinor": 35000,
  "npcRole": "leto_tleilaxu_ghola",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "sigma-draconis-iv",
    "dimension": "NORMAL",
    "world": "Sigmadraken IV"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "The fixer is a Tleilaxu go-between; Ordos is cold and quiet, and information is the only currency here.",
   "context": "Reach Sigmadraken IV and obtain 2 diamonds to buy the fixer's ledger.",
   "turnIn": "The fixer gives you a name and a Guild heighliner schedule."
  },
  "itemReward": null
 },
 {
  "id": "POL-LETO-GUILD",
  "title": "A Navigator's Price",
  "objective": "Descend to the End of Sigmadraken IV and find the Guild Navigator's agent. The Guild knows every ship that left Arrakis.",
  "metric": "leto-contact-navigator",
  "target": 1,
  "requires": [
   "POL-LETO-ORDOS"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 700,
  "amountMinor": 40000,
  "npcRole": "leto_navigator",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "sigma-draconis-iv",
    "dimension": "END",
    "world": "Sigmadraken IV End"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "A Guild Navigator folds space and sees every course. The price of his word is high, and the Guild keeps neutral appearances.",
   "context": "Descend to the End of Sigmadraken IV and find the Guild Navigator's agent. The Guild knows every ship that left Arrakis.",
   "turnIn": "He gives you one coordinate: the dune sea south of Sietch Tabr."
  },
  "itemReward": "leto/jacurutu-sand-compass"
 },
 {
  "id": "POL-LETO-RETURN",
  "title": "The Sea That Walks",
  "objective": "Return to Sietch Tabr and bring the water ring and the sandtrout token to the Steward.",
  "metric": "leto-contact-finale",
  "target": 1,
  "requires": [
   "POL-LETO-GUILD"
  ],
  "requiresAny": [],
  "branch": "leto-search",
  "season": "S01",
  "revision": 1,
  "optional": true,
  "verifiedOnly": true,
  "xpType": "pol",
  "issuer": "stilgar_tabr",
  "issuerName": "Sietch Tabr",
  "xp": 1500,
  "amountMinor": 75000,
  "npcRole": "leto_stilgar",
  "executionRequirements": {
   "website": false,
   "minecraft": {
    "server": "arrakis",
    "dimension": "NORMAL",
    "world": "Arrakduin"
   }
  },
  "dialogue": {
   "version": 1,
   "introduction": "Everything has led back to the sand. The trail of Leto II leads to the old sietch, and the boy already knows you are coming.",
   "context": "Return to Sietch Tabr and bring the water ring and the sandtrout token to the Steward.",
   "turnIn": "You have found the trace of a boy who will become more than a man. The Search is over, but the Golden Path is long."
  },
  "itemReward": "leto/golden-path-seal"
 }
];
export const LETO_QUESTS=Object.freeze(rows.map(q=>Object.freeze({...q,requires:Object.freeze(q.requires),requiresAny:Object.freeze([]),executionRequirements:Object.freeze({website:false,minecraft:Object.freeze(q.executionRequirements.minecraft)}),dialogue:Object.freeze(q.dialogue)})));
export const LETO_BRANCH=Object.freeze({id:'leto-search',office:null,title:'The Search for Leto II',issuer:'stilgar_tabr',issuerName:'Sietch Tabr',theme:'Thirteen steps, eight worlds, one boy · Reputation XP',xpType:'pol',quests:LETO_QUESTS,decisions:[]});
export const LETO_CATEGORY=Object.freeze({"id": "golden-path", "title": "The Golden Path", "tagline": "Seek the son of Muad'Dib across every world.", "accent": "#e0b04a", "icon": "quests/golden-path", "branches": ["leto-search"]});
