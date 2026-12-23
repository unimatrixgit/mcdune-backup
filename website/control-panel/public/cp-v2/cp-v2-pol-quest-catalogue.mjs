import {polQuestDialogue,polQuestContact} from './cp-v2-pol-dialogue.mjs';
import {LETO_BRANCH,LETO_QUESTS} from './cp-v2-leto-quests.mjs';
import {FAITH_QUEST_BRANCHES} from './cp-v2-faith-quests.mjs';
import {ELYTRA_BRANCH} from './cp-v2-elytra-quests.mjs';
import {WAR_QUEST_BRANCH} from './cp-v2-war-quests.mjs';
import {FREMEN_HUSBANDRY_BRANCH} from './cp-v2-fremen-husbandry.mjs';
import {BOUNTY_BRANCH} from './cp-v2-bounty-quests.mjs';
import {SPICE_UPGRADE_BRANCH} from './cp-v2-spice-upgrading.mjs';
// Server-owned content shared with the existing quest and POL Decision interfaces.
// Reward amounts, decision costs and timings require explicit configuration.
const freeze=v=>{if(v&&typeof v==='object'){Object.values(v).forEach(freeze);Object.freeze(v);}return v;};
export const POL_QUEST_BRANCHES=freeze([
  {
    "id": "atreides",
    "office": "ATR",
    "title": "House Aerdrecht",
    "issuer": "thufir_hawat",
    "issuerName": "Thufir Hawat",
    "theme": "Intelligence, counterespionage and House loyalty",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-ATREIDES-01",
        "title": "Verify the Report",
        "objective": "Verify an intelligence report against its authoritative sources.",
        "metric": "pol-verified-report",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "atreides",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-ATREIDES-02",
        "title": "A House Without Leaks",
        "objective": "Complete a counterintelligence contract.",
        "metric": "pol-counterintelligence",
        "target": 1,
        "requires": [
          "POL-ATREIDES-01"
        ],
        "requiresAny": [],
        "branch": "atreides",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-ATREIDES-03",
        "title": "The Reliable Witness",
        "objective": "Complete a verified evidence dossier.",
        "metric": "pol-evidence-dossier",
        "target": 1,
        "requires": [
          "POL-ATREIDES-02"
        ],
        "requiresAny": [],
        "branch": "atreides",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-ATREIDES-D01",
        "office": "ATR",
        "category": "political",
        "kind": "Decision",
        "title": "Expand the Intelligence Network",
        "effect": "Support intelligence quest rewards through a disclosed funded budget.",
        "rewardScope": "intelligence",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-ATREIDES-D02",
        "office": "ATR",
        "category": "communal",
        "kind": "Decision",
        "title": "Strengthen House Loyalty",
        "effect": "Support House-service quest rewards without granting political office.",
        "rewardScope": "house-service",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-ATREIDES-D03",
        "office": "ATR",
        "category": "political",
        "kind": "Decision",
        "title": "Counterintelligence Sweep",
        "effect": "Commission counterintelligence against eligible operations.",
        "rewardScope": "counterintelligence",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "harkonnen",
    "office": "HAR",
    "title": "House Harkveen",
    "issuer": "piter_de_vries",
    "issuerName": "Piter de Vries",
    "theme": "Sabotage, manipulation and covert operations",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-HARKONNEN-01",
        "title": "Pressure Points",
        "objective": "Complete an eligible covert intelligence contract.",
        "metric": "pol-covert-intelligence",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "harkonnen",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-HARKONNEN-02",
        "title": "A Compromised Shipment",
        "objective": "After accepting this Harkonnen assignment, accept and complete a new actual paid Arrakis bounty contract. The original accepted contract must be the one completed.",
        "metric": "pol-sabotage",
        "target": 1,
        "requires": [
          "POL-HARKONNEN-01"
        ],
        "requiresAny": [],
        "branch": "harkonnen",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-HARKONNEN-03",
        "title": "The Hidden Beneficiary",
        "objective": "Trace a contract beneficiary using verified evidence.",
        "metric": "pol-beneficiary-investigation",
        "target": 1,
        "requires": [
          "POL-HARKONNEN-02"
        ],
        "requiresAny": [],
        "branch": "harkonnen",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-HARKONNEN-D01",
        "office": "HAR",
        "category": "political",
        "kind": "Decision",
        "title": "Coordinate Covert Operations",
        "effect": "Support verified covert-operation rewards from the authorised budget.",
        "rewardScope": "covert",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-HARKONNEN-D02",
        "office": "HAR",
        "category": "economic",
        "kind": "Decision",
        "title": "Disrupt Rival Logistics",
        "effect": "Commission eligible sabotage and interdiction contracts.",
        "rewardScope": "interdiction",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-HARKONNEN-D03",
        "office": "HAR",
        "category": "communal",
        "kind": "Decision",
        "title": "Consolidate Internal Security",
        "effect": "Support protection and counterintelligence contracts.",
        "rewardScope": "protection",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "corrino",
    "office": "COR",
    "title": "House Korenholt",
    "issuer": "hasimir_fenring",
    "issuerName": "Count Hasimir Fenring",
    "theme": "Imperial intelligence, diplomacy and covert work",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-CORRINO-01",
        "title": "The Emperor’s Dispatch",
        "objective": "Deliver a verified confidential diplomatic dispatch.",
        "metric": "pol-diplomatic-dispatch",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "corrino",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-CORRINO-02",
        "title": "An Uncomfortable Agreement",
        "objective": "Complete an authorised diplomatic agreement.",
        "metric": "pol-diplomatic-agreement",
        "target": 1,
        "requires": [
          "POL-CORRINO-01"
        ],
        "requiresAny": [],
        "branch": "corrino",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-CORRINO-03",
        "title": "The Invisible Hand",
        "objective": "Complete an eligible Imperial intelligence contract.",
        "metric": "pol-imperial-intelligence",
        "target": 1,
        "requires": [
          "POL-CORRINO-02"
        ],
        "requiresAny": [],
        "branch": "corrino",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-CORRINO-D01",
        "office": "COR",
        "category": "political",
        "kind": "Decision",
        "title": "Coordinate Imperial Intelligence",
        "effect": "Support authorised Imperial intelligence quest rewards.",
        "rewardScope": "intelligence",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-CORRINO-D02",
        "office": "COR",
        "category": "communal",
        "kind": "Decision",
        "title": "Secure Diplomatic Channels",
        "effect": "Commission and support confidential diplomatic missions.",
        "rewardScope": "diplomacy",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-CORRINO-D03",
        "office": "COR",
        "category": "economic",
        "kind": "Decision",
        "title": "Protect Imperial Supply",
        "effect": "Support verified supply protection contracts.",
        "rewardScope": "supply-protection",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "ordos",
    "office": "ORD",
    "title": "House Oordwijk",
    "issuer": "roma_atani",
    "issuerName": "Roma Atani",
    "theme": "Economic espionage and strategic trade",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-ORDOS-01",
        "title": "Follow the Ledger",
        "objective": "Verify a trade intelligence dossier.",
        "metric": "pol-trade-intelligence",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "ordos",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-ORDOS-02",
        "title": "A Market Opportunity",
        "objective": "Surrender four genuine Refined Spice to Roma Atani on Sigma Draconis IV after your trade intelligence dossier.",
        "metric": "pol-strategic-procurement",
        "target": 1,
        "requires": [
          "POL-ORDOS-01"
        ],
        "requiresAny": [],
        "branch": "ordos",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-ORDOS-03",
        "title": "The Quiet Acquisition",
        "objective": "After accepting the mission, buy a real item from another Exchange seller and wait for the posted central payment.",
        "metric": "pol-settled-acquisition",
        "target": 1,
        "requires": [
          "POL-ORDOS-02"
        ],
        "requiresAny": [],
        "branch": "ordos",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-ORDOS-D01",
        "office": "ORD",
        "category": "economic",
        "kind": "Decision",
        "title": "Expand Commercial Intelligence",
        "effect": "Support economic intelligence quests through a funded budget.",
        "rewardScope": "trade-intelligence",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-ORDOS-D02",
        "office": "ORD",
        "category": "economic",
        "kind": "Decision",
        "title": "Secure Strategic Supplies",
        "effect": "Commission procurement of eligible strategic goods.",
        "rewardScope": "procurement",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-ORDOS-D03",
        "office": "ORD",
        "category": "political",
        "kind": "Decision",
        "title": "Deploy Trade Advisers",
        "effect": "Support diplomatic trade quests without transferring office authority.",
        "rewardScope": "trade-diplomacy",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "fremen",
    "office": "FRE",
    "title": "Fremen",
    "issuer": "stilgar",
    "issuerName": "Stilgar",
    "theme": "Water, spice, survival and tribal politics",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-FREMEN-01",
        "title": "Water Accounted For",
        "objective": "Surrender six genuine Water Vials to Stilgar on Arrakis.",
        "metric": "pol-water-supply",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "fremen",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-FREMEN-02",
        "title": "The Spice Trail",
        "objective": "Seal twelve genuine raw Spice with Edric in Vaerkring, take a confirmed Guild passage to Arrakis and surrender the same original parcel to Stilgar.",
        "metric": "pol-spice-transport",
        "target": 1,
        "requires": [
          "POL-FREMEN-01"
        ],
        "requiresAny": [],
        "branch": "fremen",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-FREMEN-03",
        "title": "An Obligation to the Sietch",
        "objective": "Surrender one genuine Farmer’s Bucket to Stilgar for the sietch water supplies.",
        "metric": "pol-sietch-service",
        "target": 1,
        "requires": [
          "POL-FREMEN-02"
        ],
        "requiresAny": [],
        "branch": "fremen",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-FREMEN-D01",
        "office": "FRE",
        "category": "economic",
        "kind": "Decision",
        "title": "Conserve the Water Reserves",
        "effect": "Prioritise and support verified water supply quests.",
        "rewardScope": "water-supply",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-FREMEN-D02",
        "office": "FRE",
        "category": "political",
        "kind": "Decision",
        "title": "Guard the Spice Routes",
        "effect": "Commission eligible spice-route protection.",
        "rewardScope": "spice-protection",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-FREMEN-D03",
        "office": "FRE",
        "category": "communal",
        "kind": "Decision",
        "title": "Fulfil the Sietch Obligations",
        "effect": "Support verified service missions for the sietch.",
        "rewardScope": "sietch-service",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "bene",
    "office": "BG",
    "title": "Veiled Concord",
    "issuer": "jessica_atreides",
    "issuerName": "Lady Jessica",
    "theme": "Political influence, information and confidential diplomacy",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-BENE-01",
        "title": "The Sisterhood’s Whisper",
        "objective": "Complete a confidential diplomatic assignment.",
        "metric": "pol-confidential-diplomacy",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "bene",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-BENE-02",
        "title": "Observe the Great Houses",
        "objective": "Verify a political intelligence dossier.",
        "metric": "pol-political-intelligence",
        "target": 1,
        "requires": [
          "POL-BENE-01"
        ],
        "requiresAny": [],
        "branch": "bene",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-BENE-03",
        "title": "A Confidential Accord",
        "objective": "Complete an authorised confidential agreement.",
        "metric": "pol-confidential-agreement",
        "target": 1,
        "requires": [
          "POL-BENE-02"
        ],
        "requiresAny": [],
        "branch": "bene",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-BENE-D01",
        "office": "BG",
        "category": "political",
        "kind": "Decision",
        "title": "Activate the Sisterhood’s Network",
        "effect": "Support intelligence quests with an explicitly funded reward bonus.",
        "rewardScope": "intelligence",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-BENE-D02",
        "office": "BG",
        "category": "political",
        "kind": "Decision",
        "title": "Place a Political Adviser",
        "effect": "Support an eligible organisation’s diplomatic quests without governing rights.",
        "rewardScope": "diplomacy",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-BENE-D03",
        "office": "BG",
        "category": "communal",
        "kind": "Decision",
        "title": "Invoke the Missionaria Protectiva",
        "effect": "Open and support a reviewed influence and reputation quest branch.",
        "rewardScope": "influence",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "guild",
    "office": "SG",
    "title": "Spacing Guild",
    "issuer": "guild_navigator",
    "issuerName": "Guild Navigator",
    "theme": "Transport, logistics and trade routes",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-GUILD-01",
        "title": "Chart the Passage",
        "objective": "Verify a permitted transport route.",
        "metric": "pol-verified-route",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "guild",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-GUILD-02",
        "title": "A Reliable Manifest",
        "objective": "Seal four genuine raw Spice with Edric, take a confirmed Guild passage to your native House world and surrender the original parcel to the assigned House contact.",
        "metric": "pol-verified-manifest",
        "target": 1,
        "requires": [
          "POL-GUILD-01"
        ],
        "requiresAny": [],
        "branch": "guild",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-GUILD-03",
        "title": "Keep the Routes Open",
        "objective": "Seal two genuine Refined Spice with Edric, complete a new confirmed Guild passage and surrender the original supply parcel to your assigned House contact.",
        "metric": "pol-route-service",
        "target": 1,
        "requires": [
          "POL-GUILD-02"
        ],
        "requiresAny": [],
        "branch": "guild",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-GUILD-D01",
        "office": "SG",
        "category": "economic",
        "kind": "Decision",
        "title": "Secure the Shipping Lanes",
        "effect": "Commission and support eligible transport protection.",
        "rewardScope": "transport-protection",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-GUILD-D02",
        "office": "SG",
        "category": "economic",
        "kind": "Decision",
        "title": "Coordinate Guild Logistics",
        "effect": "Support verified transport quest rewards.",
        "rewardScope": "transport",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-GUILD-D03",
        "office": "SG",
        "category": "political",
        "kind": "Decision",
        "title": "Negotiate Passage",
        "effect": "Use existing transport authority to support permitted-route diplomacy.",
        "rewardScope": "route-diplomacy",
        "authority": "current-political-office-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "smugglers",
    "office": null,
    "title": "Smuggling Jobs · Smuggler Network",
    "issuer": null,
    "issuerName": null,
    "theme": "Clandestine transport and opposing contracts",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-SMUGGLERS-01",
        "title": "A Quiet Introduction",
        "objective": "Accept an authorised introduction to the underground network.",
        "metric": "pol-smuggler-introduction",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "smugglers",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-02",
        "title": "Sealed Cargo",
        "objective": "Deliver the exact contracted cargo and quantity.",
        "metric": "pol-sealed-cargo",
        "target": 1,
        "requires": [
          "POL-SMUGGLERS-01"
        ],
        "requiresAny": [],
        "branch": "smugglers",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-03",
        "title": "Beyond the Manifest",
        "objective": "Complete a verified restricted-cargo delivery.",
        "metric": "pol-restricted-delivery",
        "target": 1,
        "requires": [
          "POL-SMUGGLERS-02"
        ],
        "requiresAny": [],
        "branch": "smugglers",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-04",
        "title": "The Alternate Route",
        "objective": "Deliver through the contract’s selected eligible route.",
        "metric": "pol-alternate-route",
        "target": 1,
        "requires": [
          "POL-SMUGGLERS-03"
        ],
        "requiresAny": [],
        "branch": "smugglers",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-05",
        "title": "Eyes on the Shipment",
        "objective": "Win a delivery contract opposed by eligible interdiction.",
        "metric": "pol-opposed-delivery",
        "target": 1,
        "requires": [
          "POL-SMUGGLERS-04"
        ],
        "requiresAny": [],
        "branch": "smugglers",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-06",
        "title": "Ghost Cargo",
        "objective": "Complete two distinct native contracts over at least 128 blocks each after the opposed delivery milestone.",
        "metric": "pol-ghost-cargo",
        "target": 2,
        "requires": [
          "POL-SMUGGLERS-05"
        ],
        "requiresAny": [],
        "branch": "smugglers",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-SMUGGLERS-D01",
        "office": null,
        "category": "economic",
        "kind": "Decision",
        "title": "Establish a Shadow Route",
        "effect": "Support eligible clandestine deliveries on a scoped route.",
        "rewardScope": "clandestine-transport",
        "authority": "current-protected-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-D02",
        "office": null,
        "category": "economic",
        "kind": "Decision",
        "title": "Finance Discreet Logistics",
        "effect": "Reserve disclosed funding for clandestine transport contracts.",
        "rewardScope": "clandestine-funding",
        "authority": "current-protected-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-SMUGGLERS-D03",
        "office": null,
        "category": "political",
        "kind": "Decision",
        "title": "Protect the Network",
        "effect": "Commission counterintelligence and protection for eligible operations.",
        "rewardScope": "counterintelligence",
        "authority": "current-protected-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "clan",
    "office": null,
    "title": "Clan contracts",
    "issuer": null,
    "issuerName": null,
    "theme": "Escort, interdiction, protection and counterintelligence",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-CLAN-01",
        "title": "Escort the Caravan",
        "objective": "At Edric, pair with a fellow clan member on this mission, seal four Raw Spice, complete both confirmed Guild arrivals within two minutes and deliver the original parcel.",
        "metric": "pol-escort",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "clan",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-CLAN-02",
        "title": "Close the Passage",
        "objective": "As a current clan member, accept and complete a distinct new native Arrakis bounty contract after accepting this mission.",
        "metric": "pol-interdiction",
        "target": 1,
        "requires": [
          "POL-CLAN-01"
        ],
        "requiresAny": [],
        "branch": "clan",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-CLAN-03",
        "title": "Bring Them Home",
        "objective": "Accept a company recovery assignment at Edric, collect its original sealed parcel, take the assigned confirmed Guild passage and deliver it.",
        "metric": "pol-cargo-recovery",
        "target": 1,
        "requires": [
          "POL-CLAN-02"
        ],
        "requiresAny": [],
        "branch": "clan",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-CLAN-04",
        "title": "An Unbroken Watch",
        "objective": "Accept a company protection assignment at Edric and take your own confirmed Guild passage within two minutes of the carrier; the carrier must deliver the parcel.",
        "metric": "pol-protection",
        "target": 1,
        "requires": [
          "POL-CLAN-03"
        ],
        "requiresAny": [],
        "branch": "clan",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-CLAN-D01",
        "office": null,
        "category": "political",
        "kind": "Decision",
        "title": "Mobilise the Escorts",
        "effect": "Fund a temporary quest-reward bonus for eligible escorts.",
        "rewardScope": "escort",
        "authority": "current-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-CLAN-D02",
        "office": null,
        "category": "political",
        "kind": "Decision",
        "title": "Counterintelligence Sweep",
        "effect": "Commission eligible counterintelligence work.",
        "rewardScope": "counterintelligence",
        "authority": "current-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-CLAN-D03",
        "office": null,
        "category": "economic",
        "kind": "Decision",
        "title": "Secure the Passage",
        "effect": "Commission eligible route protection.",
        "rewardScope": "route-protection",
        "authority": "current-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  {
    "id": "company",
    "office": null,
    "title": "Company contracts",
    "issuer": null,
    "issuerName": null,
    "theme": "Procurement, finance and non-PvP logistics",
    "xpType": "pol",
    "quests": [
      {
        "id": "POL-COMPANY-01",
        "title": "A Reliable Supplier",
        "objective": "Surrender eight genuine raw Spice to Roma Atani on Sigma Draconis IV.",
        "metric": "pol-procurement",
        "target": 1,
        "requires": [],
        "requiresAny": [],
        "branch": "company",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-COMPANY-02",
        "title": "The Missing Consignment",
        "objective": "At Edric, commission an eligible clan member and surrender eight Raw Spice into their assigned escrow parcel; the assigned carrier must collect and deliver it.",
        "metric": "pol-commissioned-recovery",
        "target": 1,
        "requires": [
          "POL-COMPANY-01"
        ],
        "requiresAny": [],
        "branch": "company",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-COMPANY-03",
        "title": "Discreet Logistics",
        "objective": "As a current company member, accept a new native Smuggler contract after this mission starts and deliver its exact assigned cargo to a different eligible contact before the deadline.",
        "metric": "pol-discreet-logistics",
        "target": 1,
        "requires": [
          "POL-COMPANY-02"
        ],
        "requiresAny": [],
        "branch": "company",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      },
      {
        "id": "POL-COMPANY-04",
        "title": "A Price for Protection",
        "objective": "At Edric, pair with an eligible clan member, seal four Refined Spice, complete both confirmed arrivals within two minutes and personally deliver the original parcel.",
        "metric": "pol-protected-delivery",
        "target": 1,
        "requires": [
          "POL-COMPANY-03"
        ],
        "requiresAny": [],
        "branch": "company",
        "season": "S01",
        "revision": 1,
        "optional": false,
        "verifiedOnly": true,
        "xpType": "pol"
      }
    ],
    "decisions": [
      {
        "id": "POL-COMPANY-D01",
        "office": null,
        "category": "economic",
        "kind": "Decision",
        "title": "Secure the Supply Chain",
        "effect": "Support verified procurement and recovery quests.",
        "rewardScope": "supply",
        "authority": "current-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-COMPANY-D02",
        "office": null,
        "category": "economic",
        "kind": "Decision",
        "title": "Finance Discreet Logistics",
        "effect": "Fund eligible clandestine transport contracts.",
        "rewardScope": "clandestine-funding",
        "authority": "current-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      },
      {
        "id": "POL-COMPANY-D03",
        "office": null,
        "category": "political",
        "kind": "Decision",
        "title": "Commission Caravan Protection",
        "effect": "Hire eligible clan escorts; the company gains no PvP rights.",
        "rewardScope": "escort",
        "authority": "current-organisation-deed",
        "requiresFunding": true,
        "executionStatus": "requires-domain-configuration",
        "xpType": "pol"
      }
    ]
  },
  ...FAITH_QUEST_BRANCHES,
  FREMEN_HUSBANDRY_BRANCH,
  BOUNTY_BRANCH,
  SPICE_UPGRADE_BRANCH,
  ELYTRA_BRANCH,
  WAR_QUEST_BRANCH,
  LETO_BRANCH
]);
const gameplayMetrics=new Set(['pol-verified-report','pol-counterintelligence','pol-evidence-dossier','pol-covert-intelligence','pol-beneficiary-investigation','pol-diplomatic-dispatch','pol-diplomatic-agreement','pol-imperial-intelligence','pol-trade-intelligence','pol-confidential-diplomacy','pol-political-intelligence','pol-confidential-agreement','pol-smuggler-introduction','pol-sabotage','pol-water-supply','pol-procurement','pol-strategic-procurement','pol-settled-acquisition','pol-spice-transport','pol-sietch-service','pol-verified-route','pol-verified-manifest','pol-route-service','pol-sealed-cargo','pol-restricted-delivery','pol-alternate-route','pol-opposed-delivery','pol-ghost-cargo','pol-escort','pol-interdiction','pol-cargo-recovery','pol-protection','pol-commissioned-recovery','pol-discreet-logistics','pol-protected-delivery']);
const withDialogue=d=>Object.freeze({...d,npcRole:polQuestContact(d),dialogue:polQuestDialogue(d)});
export const POL_QUEST_DEFINITIONS=Object.freeze(POL_QUEST_BRANCHES.flatMap(b=>b===LETO_BRANCH?LETO_QUESTS:b.quests.map((q,index)=>withDialogue({...q,issuer:q.issuer||b.issuer||({smugglers:"esmar_tuek",clan:"gurney_halleck",company:"roma_atani"})[b.id],issuerName:q.issuerName||b.issuerName||({smugglers:"Esmar Tuek",clan:"Gurney Halleck",company:"Roma Atani"})[b.id],objective:q.objective,xp:q.xp??150+index*50,executionRequirements:Object.freeze({website:true,minecraft:gameplayMetrics.has(q.metric)||['elytra','war-service','fremen-husbandry','bounty-jobs','spice-upgrading'].includes(q.branch)})}))));
export function polBranch(id){return POL_QUEST_BRANCHES.find(b=>b.id===id||b.office===id)||null;}
