import {naibDecision} from '../naib-council-policy.mjs';
import {POLITICAL_DECISION_CATALOGUE} from '../political-decision-policy.mjs';
import {CLAN_FAITH_DECISIONS} from '../clan-faith-policy.mjs';
import {HOUSE_FAITH_DECISIONS} from '../house-faith-policy.mjs';
import {TRADE_DECISIONS} from '../world-trade-policy.mjs';
import {decisionCooldownMs} from '../action-cooldown-policy.mjs';
import {IMPERIAL_PASSAGE_DECISION} from '../imperial-passage-policy.mjs';
import {FAITH_BLESSING_CATALOGUE} from '../faith-blessing-policy.mjs';
// Accepted proposals with connected fixed policies. Only domain adapters can
// execute them; catalogue fields never establish state or authority.
export const MISSION_BRANCHES=[
  {
    "id": "a",
    "title": "House Prologue & Onboarding",
    "missions": [
      {
        "id": "S1-A-01",
        "title": "Complete onboarding",
        "optional": false
      },
      {
        "id": "S1-A-02",
        "title": "Choose faction",
        "optional": false
      },
      {
        "id": "S1-A-03",
        "title": "Complete player profile",
        "optional": false
      },
      {
        "id": "S1-A-04",
        "title": "Use Spacing Guild travel",
        "optional": false
      },
      {
        "id": "S1-A-05",
        "title": "Complete Imperial Citizen introduction",
        "optional": false
      }
    ]
  },
  {
    "id": "b",
    "title": "Economy & Banking",
    "missions": [
      {
        "id": "S1-B-01",
        "title": "Earn 1,000 DM",
        "optional": false
      },
      {
        "id": "S1-B-02",
        "title": "Make first bank deposit",
        "optional": false
      },
      {
        "id": "S1-B-03",
        "title": "Complete bank transfer",
        "optional": false
      },
      {
        "id": "S1-B-04",
        "title": "Make first shop purchase",
        "optional": false
      },
      {
        "id": "S1-B-05",
        "title": "Earn 25,000 DM cumulatively",
        "optional": false
      },
      {
        "id": "S1-B-06",
        "title": "Earn 100,000 DM cumulatively",
        "optional": false
      },
      {
        "id": "S1-B-07",
        "title": "Earn 500,000 DM cumulatively",
        "optional": false
      }
    ]
  },
  {
    "id": "c",
    "title": "Spice Harvesting",
    "missions": [
      {
        "id": "S1-C-01",
        "title": "Harvest 100 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-02",
        "title": "Harvest 1,000 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-03",
        "title": "Harvest 5,000 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-04",
        "title": "Harvest 25,000 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-05",
        "title": "Harvest 100,000 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-06",
        "title": "Harvest 250,000 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-07",
        "title": "Harvest 500,000 verified spice",
        "optional": false
      },
      {
        "id": "S1-C-08",
        "title": "Harvest 1,000,000 verified spice",
        "optional": false
      }
    ]
  },
  {
    "id": "d",
    "title": "Survival & Exploration",
    "missions": [
      {
        "id": "S1-D-01",
        "title": "Visit Arrakis",
        "optional": false
      },
      {
        "id": "S1-D-02",
        "title": "Survive 30 active minutes",
        "optional": false
      },
      {
        "id": "S1-D-03",
        "title": "Discover a sietch",
        "optional": false
      },
      {
        "id": "S1-D-04",
        "title": "Discover an oasis",
        "optional": false
      },
      {
        "id": "S1-D-05",
        "title": "Visit all accessible planets",
        "optional": false
      },
      {
        "id": "S1-D-06",
        "title": "Survive 10 active hours on Arrakis",
        "optional": false
      },
      {
        "id": "S1-D-07",
        "title": "Complete advanced survival challenges",
        "optional": false
      }
    ]
  },
  {
    "id": "e",
    "title": "Careers & Jobs",
    "missions": [
      {
        "id": "S1-E-01",
        "title": "Complete 1 job",
        "optional": false
      },
      {
        "id": "S1-E-02",
        "title": "Complete 5 jobs",
        "optional": false
      },
      {
        "id": "S1-E-03",
        "title": "Complete 20 jobs",
        "optional": false
      },
      {
        "id": "S1-E-04",
        "title": "Complete 50 jobs",
        "optional": false
      },
      {
        "id": "S1-E-05",
        "title": "Complete 100 jobs",
        "optional": false
      },
      {
        "id": "S1-E-06",
        "title": "Accept employment — optional",
        "optional": true
      },
      {
        "id": "S1-E-07",
        "title": "Receive wages — optional",
        "optional": true
      }
    ]
  },
  {
    "id": "f",
    "title": "Community & Recognition",
    "missions": [
      {
        "id": "S1-F-01",
        "title": "Complete forum registration",
        "optional": false
      },
      {
        "id": "S1-F-02",
        "title": "Publish first eligible post",
        "optional": false
      },
      {
        "id": "S1-F-03",
        "title": "Publish 10 eligible contributions",
        "optional": false
      },
      {
        "id": "S1-F-04",
        "title": "Publish 25 eligible contributions",
        "optional": false
      },
      {
        "id": "S1-F-05",
        "title": "Publish 50 eligible contributions",
        "optional": false
      },
      {
        "id": "S1-F-06",
        "title": "Publish 100 eligible contributions",
        "optional": false
      },
      {
        "id": "S1-F-07",
        "title": "Earn an eligible existing seal or award",
        "optional": false
      }
    ]
  },
  {
    "id": "g",
    "title": "Civic Participation",
    "missions": [
      {
        "id": "S1-G-01",
        "title": "Explore the political interface",
        "optional": false
      },
      {
        "id": "S1-G-02",
        "title": "Complete a civic participation activity",
        "optional": false
      },
      {
        "id": "S1-G-03",
        "title": "Cast an election vote or complete an equivalent civic objective",
        "optional": false
      },
      {
        "id": "S1-G-04",
        "title": "Complete additional civic objectives",
        "optional": false
      },
      {
        "id": "S1-G-05",
        "title": "Participate in a public event or an always-available equivalent",
        "optional": false
      }
    ]
  },
  {
    "id": "h",
    "title": "Equipment & Upgrades",
    "missions": [
      {
        "id": "S1-H-01",
        "title": "Obtain faction kit",
        "optional": false
      },
      {
        "id": "S1-H-02",
        "title": "Repair Your Starter Kit",
        "optional": false
      },
      {
        "id": "S1-H-03",
        "title": "Use equipment in gameplay",
        "optional": false
      },
      {
        "id": "S1-H-04",
        "title": "Complete first Mark upgrade",
        "optional": false
      },
      {
        "id": "S1-H-05",
        "title": "Complete first rarity enhancement",
        "optional": false
      },
      {
        "id": "S1-H-06",
        "title": "Upgrade an item to Mark VII",
        "optional": false
      },
      {
        "id": "S1-H-07",
        "title": "Upgrade an item to Mark XII",
        "optional": false
      },
      {
        "id": "S1-H-08",
        "title": "Upgrade an item to Mark XIV",
        "optional": false
      }
    ]
  },
  {
    "id": "i",
    "title": "Kit Design & Trading",
    "missions": [
      {
        "id": "S1-I-01",
        "title": "Create first valid kit design",
        "optional": false
      },
      {
        "id": "S1-I-02",
        "title": "Publish first kit listing",
        "optional": false
      },
      {
        "id": "S1-I-03",
        "title": "Sell 1 kit — prestige",
        "optional": true
      },
      {
        "id": "S1-I-04",
        "title": "Sell 5 kits — prestige",
        "optional": true
      },
      {
        "id": "S1-I-05",
        "title": "Sell 25 kits — prestige",
        "optional": true
      },
      {
        "id": "S1-I-06",
        "title": "Sell 100 kits — prestige",
        "optional": true
      },
      {
        "id": "S1-I-07",
        "title": "Sell 500 kits — prestige",
        "optional": true
      }
    ]
  },
  {
    "id": "discoveries",
    "title": "Discoveries",
    "missions": [
      {
        "id": "S1-DISCOVERY",
        "title": "Discover the hidden stories of the realm",
        "optional": true,
        "hidden": true
      }
    ]
  }
];
export const DECISION_CATALOGUE=[
  IMPERIAL_PASSAGE_DECISION,
  ...FAITH_BLESSING_CATALOGUE.filter(d=>d.office==='NF'),
  {
    "id": "IMP-01",
    "title": "Pax Imperialis",
    "effect": "72-hour Arrakis peace; factions have 24h to accept/reject",
    "level": 50,
    "xp": 1500,
    "cost": "50,000 / 7d",
    "office": "IMP"
  },
  {
    "id": "IMP-02",
    "title": "Travel Charter",
    "effect": "72-hour sanctioned Arrakis travel for eligible organization",
    "level": 15,
    "xp": 250,
    "cost": "10,000 / 24h",
    "office": "IMP"
  },
  {
    "id": "IMP-03",
    "title": "Appoint Steward",
    "effect": "Issue delegated Arrakis office deed to accepting candidate",
    "level": 30,
    "xp": 500,
    "cost": "5,000 / 48h replacement",
    "office": "IMP"
  },
  {
    "id": "IMP-04",
    "title": "Imperial Proclamation",
    "effect": "Publish official political announcement",
    "level": 5,
    "xp": 100,
    "cost": "1,000 / 6h",
    "office": "IMP"
  },
  {
    "id": "IMP-05",
    "title": "Convene Landsraad",
    "effect": "Open 72-hour political assembly and resolution vote",
    "level": 25,
    "xp": 400,
    "cost": "5,000 / 72h",
    "office": "IMP"
  },
  {
    "id": "IMP-06",
    "title": "Imperial Subsidy",
    "effect": "Fund approved project up to 50,000, milestone-based",
    "level": 35,
    "xp": 600,
    "cost": "2,500 admin / 72h",
    "office": "IMP"
  },
  {
    "id": "IMP-07",
    "title": "Imperial Sanction",
    "effect": "Restrict new Imperial benefits for 72h after review",
    "level": 55,
    "xp": 1200,
    "cost": "25,000 / 7d",
    "office": "IMP"
  },
  {
    "id": "IMP-08",
    "title": "Secret Patronage",
    "effect": "Covertly fund eligible initiative up to 15,000",
    "level": 45,
    "xp": 900,
    "cost": "5,000 admin / 7d",
    "office": "IMP"
  },
  {
    "id": "IMP-09",
    "title": "Imperial Honour",
    "effect": "Award 30-day ceremonial seal/title",
    "level": 20,
    "xp": 300,
    "cost": "5,000 / 48h",
    "office": "IMP"
  },
  {
    "id": "ATR-01",
    "title": "Atreides Patronage",
    "effect": "10,000 development allocation to Caladan clan",
    "level": 10,
    "xp": 200,
    "cost": "10,000 / 72h",
    "office": "ATR"
  },
  {
    "id": "ATR-02",
    "title": "Council of Caladan",
    "effect": "48-hour clan consultation and nonbinding vote",
    "level": 15,
    "xp": 250,
    "cost": "2,000 / 48h",
    "office": "ATR"
  },
  {
    "id": "ATR-03",
    "title": "Honour of the Duke",
    "effect": "30-day Caladan ceremonial recognition",
    "level": 20,
    "xp": 300,
    "cost": "2,500 / 72h",
    "office": "ATR"
  },
  {
    "id": "ATR-04",
    "title": "Waterworld Development",
    "effect": "Fund infrastructure up to 25,000",
    "level": 25,
    "xp": 400,
    "cost": "Grant amount / 7d",
    "office": "ATR"
  },
  {
    "id": "ATR-05",
    "title": "Diplomatic Envoy",
    "effect": "Treaty proposal with 72-hour response window",
    "level": 30,
    "xp": 500,
    "cost": "2,500 / 48h",
    "office": "ATR"
  },
  {
    "id": "ATR-06",
    "title": "Shield of Caladan",
    "effect": "Voluntary defensive contract up to 20,000",
    "level": 40,
    "xp": 750,
    "cost": "Contract amount / 7d",
    "office": "ATR"
  },
  {
    "id": "ATR-07",
    "title": "Call of Loyalty",
    "effect": "Seven-day voluntary Caladan clan coalition",
    "level": 50,
    "xp": 1200,
    "cost": "5,000 / 7d",
    "office": "ATR"
  },
  {
    "id": "HAR-01",
    "title": "Industrial Quotas",
    "effect": "Seven-day opt-in production contracts",
    "level": 10,
    "xp": 200,
    "cost": "2,500 admin / 72h",
    "office": "HAR"
  },
  {
    "id": "HAR-02",
    "title": "Baronial Patronage",
    "effect": "Development funding up to 15,000",
    "level": 15,
    "xp": 250,
    "cost": "Grant amount / 72h",
    "office": "HAR"
  },
  {
    "id": "HAR-03",
    "title": "Industrial Monopoly Bid",
    "effect": "72-hour tender, 14-day exclusive government order",
    "level": 30,
    "xp": 500,
    "cost": "5,000 / 7d",
    "office": "HAR"
  },
  {
    "id": "HAR-04",
    "title": "Political Pressure",
    "effect": "72-hour contestable political censure",
    "level": 40,
    "xp": 750,
    "cost": "10,000 / 7d",
    "office": "HAR"
  },
  {
    "id": "HAR-05",
    "title": "Intelligence Network",
    "effect": "48-hour approved political investigation",
    "level": 35,
    "xp": 600,
    "cost": "7,500 / 72h",
    "office": "HAR"
  },
  {
    "id": "HAR-06",
    "title": "War Industry Contract",
    "effect": "Equipment order up to 30,000",
    "level": 25,
    "xp": 400,
    "cost": "Contract amount / 7d",
    "office": "HAR"
  },
  {
    "id": "HAR-07",
    "title": "Baron's Favour",
    "effect": "Seven-day contract invitation or honour",
    "level": 50,
    "xp": 1200,
    "cost": "5,000 / 7d",
    "office": "HAR"
  },
  {
    "id": "COR-01",
    "title": "Imperial Court Audience",
    "effect": "Official diplomatic event",
    "level": 10,
    "xp": 200,
    "cost": "1,000 / 24h",
    "office": "COR"
  },
  {
    "id": "COR-02",
    "title": "Court Patronage",
    "effect": "Project funding up to 15,000",
    "level": 15,
    "xp": 250,
    "cost": "Grant amount / 72h",
    "office": "COR"
  },
  {
    "id": "COR-03",
    "title": "Noble Recognition",
    "effect": "30-day ceremonial title/seal",
    "level": 20,
    "xp": 300,
    "cost": "2,500 / 72h",
    "office": "COR"
  },
  {
    "id": "COR-04",
    "title": "Treasury Investment",
    "effect": "Kaitain project up to 25,000",
    "level": 25,
    "xp": 400,
    "cost": "Grant amount / 7d",
    "office": "COR"
  },
  {
    "id": "COR-05",
    "title": "Court Intrigue",
    "effect": "48-hour confidential political investigation",
    "level": 40,
    "xp": 750,
    "cost": "7,500 / 72h",
    "office": "COR"
  },
  {
    "id": "COR-06",
    "title": "Dynastic Alliance",
    "effect": "14-day consenting political alliance",
    "level": 35,
    "xp": 600,
    "cost": "5,000 / 7d",
    "office": "COR"
  },
  {
    "id": "COR-07",
    "title": "Claim to Influence",
    "effect": "Petition for 14-day advisory representation",
    "level": 50,
    "xp": 1200,
    "cost": "5,000 / 7d",
    "office": "COR"
  },
  {
    "id": "ORD-01",
    "title": "Commercial Expansion",
    "effect": "10,000 company development contract",
    "level": 10,
    "xp": 200,
    "cost": "10,000 / 72h",
    "office": "ORD"
  },
  {
    "id": "ORD-02",
    "title": "Secret Consortium",
    "effect": "14-day confidential company agreement",
    "level": 35,
    "xp": 600,
    "cost": "5,000 / 7d",
    "office": "ORD"
  },
  {
    "id": "ORD-03",
    "title": "Market Intelligence",
    "effect": "Approved aggregate trade report",
    "level": 25,
    "xp": 400,
    "cost": "2,500 / 72h",
    "office": "ORD"
  },
  {
    "id": "ORD-04",
    "title": "Trade Incentive",
    "effect": "Seven-day subsidy pool up to 20,000",
    "level": 20,
    "xp": 300,
    "cost": "Pool amount / 7d",
    "office": "ORD"
  },
  {
    "id": "ORD-05",
    "title": "Shadow Negotiation",
    "effect": "Confidential proposal, 72-hour response",
    "level": 40,
    "xp": 750,
    "cost": "2,500 / 72h",
    "office": "ORD"
  },
  {
    "id": "ORD-06",
    "title": "Industrial Innovation",
    "effect": "Equipment/kit project funding up to 25,000",
    "level": 30,
    "xp": 500,
    "cost": "Grant amount / 7d",
    "office": "ORD"
  },
  {
    "id": "ORD-07",
    "title": "Economic Leverage",
    "effect": "Seven-day preferred government supply contract",
    "level": 50,
    "xp": 1200,
    "cost": "5,000 / 7d",
    "office": "ORD"
  },
  {
    "id": "FRE-01",
    "title": "Council Assembly",
    "effect": "24-hour Naib vote; one vote per sietch, more-than-half participation, simple majority; ties fail",
    "level": 10,
    "xp": 200,
    "cost": "1,000 / 24h",
    "office": "FRE"
  },
  {
    "id": "FRE-02",
    "title": "Defend Sietches",
    "effect": "Seven-day voluntary defense coalition",
    "level": 25,
    "xp": 400,
    "cost": "15,000 / 7d",
    "office": "FRE"
  },
  {
    "id": "FRE-03",
    "title": "Water Discipline",
    "effect": "Seven-day water-sharing agreement",
    "level": 20,
    "xp": 300,
    "cost": "2,500 / 72h",
    "office": "FRE"
  },
  {
    "id": "FRE-04",
    "title": "Spice Sovereignty",
    "effect": "Challenge Imperial spice concession",
    "level": 40,
    "xp": 750,
    "cost": "5,000 / 7d",
    "office": "FRE"
  },
  {
    "id": "FRE-05",
    "title": "Reject Imperial Peace",
    "effect": "Record Council rejection of Pax Imperialis",
    "level": 50,
    "xp": 1200,
    "cost": "Free / per declaration",
    "office": "FRE"
  },
  {
    "id": "FRE-06",
    "title": "Desert Alliance",
    "effect": "14-day consenting Fremen alliance",
    "level": 30,
    "xp": 500,
    "cost": "5,000 / 7d",
    "office": "FRE"
  },
  {
    "id": "FRE-07",
    "title": "Voice of Arrakis",
    "effect": "Petition Emperor/Steward, 72-hour response",
    "level": 15,
    "xp": 250,
    "cost": "1,000 / 48h",
    "office": "FRE"
  },
  {
    "id": "BG-01",
    "title": "Hidden Hand",
    "effect": "48-hour covert political operation",
    "level": 45,
    "xp": 900,
    "cost": "10,000 / 72h",
    "office": "BG"
  },
  {
    "id": "BG-02",
    "title": "Observe Candidate",
    "effect": "48-hour permitted candidate intelligence review",
    "level": 20,
    "xp": 300,
    "cost": "2,500 / 48h",
    "office": "BG"
  },
  {
    "id": "BG-03",
    "title": "Sisterhood Patronage",
    "effect": "Confidential sponsorship up to 10,000",
    "level": 25,
    "xp": 400,
    "cost": "Funding + 2,500 / 7d",
    "office": "BG"
  },
  {
    "id": "BG-04",
    "title": "Political Prophecy",
    "effect": "Publish/private intelligence assessment",
    "level": 30,
    "xp": 500,
    "cost": "5,000 / 72h",
    "office": "BG"
  },
  {
    "id": "BG-05",
    "title": "Whispered Alliance",
    "effect": "Seven-day confidential diplomatic agreement",
    "level": 35,
    "xp": 600,
    "cost": "5,000 / 7d",
    "office": "BG"
  },
  {
    "id": "BG-06",
    "title": "Unmask Conspiracy",
    "effect": "72-hour investigation and possible exposure",
    "level": 50,
    "xp": 1200,
    "cost": "10,000 / 7d",
    "office": "BG"
  },
  {
    "id": "BG-07",
    "title": "Sisterhood's Favour",
    "effect": "Seven-day diplomatic endorsement",
    "level": 15,
    "xp": 250,
    "cost": "2,500 / 72h",
    "office": "BG"
  },
  {
    "id": "SG-01",
    "title": "Guild Transport Mandate",
    "effect": "Seven-day transport agreement",
    "level": 25,
    "xp": 400,
    "cost": "5,000 / 72h",
    "office": "SG"
  },
  {
    "id": "SG-02",
    "title": "Priority Passage",
    "effect": "72-hour transport discount/priority",
    "level": 15,
    "xp": 250,
    "cost": "2,500 / 48h",
    "office": "SG"
  },
  {
    "id": "SG-03",
    "title": "Guild Subsidy",
    "effect": "Seven-day travel subsidy up to 20,000",
    "level": 20,
    "xp": 300,
    "cost": "Subsidy amount / 7d",
    "office": "SG"
  },
  {
    "id": "SG-04",
    "title": "Commercial Intelligence",
    "effect": "Aggregate transport/trade report",
    "level": 30,
    "xp": 500,
    "cost": "2,500 / 72h",
    "office": "SG"
  },
  {
    "id": "SG-05",
    "title": "Transport Surcharge",
    "effect": "Seven-day capped surcharge up to 5%",
    "level": 40,
    "xp": 750,
    "cost": "5,000 / 7d",
    "office": "SG"
  },
  {
    "id": "SG-06",
    "title": "Guild Mediation",
    "effect": "72-hour political dispute mediation",
    "level": 35,
    "xp": 600,
    "cost": "5,000 / 72h",
    "office": "SG"
  },
  {
    "id": "SG-07",
    "title": "Guild's Favour",
    "effect": "Seven-day preferred transport status",
    "level": 10,
    "xp": 200,
    "cost": "5,000 / 7d",
    "office": "SG"
  },
  {
    "id": "CLD-01",
    "title": "Clan Petition",
    "effect": "Formal grievance, 72-hour response",
    "level": 10,
    "xp": 200,
    "cost": "1,000 / 48h",
    "office": "CLD"
  },
  {
    "id": "CLD-02",
    "title": "Kanly Declaration",
    "effect": "Register homeworld clan feud",
    "level": 25,
    "xp": 400,
    "cost": "2,500 / 48h",
    "office": "CLD"
  },
  {
    "id": "CLD-03",
    "title": "Challenge Concession",
    "effect": "72-hour resource/grant dispute",
    "level": 35,
    "xp": 600,
    "cost": "2,500 / 72h",
    "office": "CLD"
  },
  {
    "id": "CLD-04",
    "title": "Clan Coalition",
    "effect": "Seven-day voluntary clan coalition",
    "level": 20,
    "xp": 300,
    "cost": "5,000 / 7d",
    "office": "CLD"
  },
  {
    "id": "CLD-05",
    "title": "Demand Representation",
    "effect": "Request hearing/vote, 72-hour response",
    "level": 30,
    "xp": 500,
    "cost": "2,500 / 72h",
    "office": "CLD"
  }
,...POLITICAL_DECISION_CATALOGUE.filter(d=>d.id.endsWith('-PROCLAIM')),...TRADE_DECISIONS.map(d=>({...d,office:({atreides:'ATR',harkonnen:'HAR',corrino:'COR',ordos:'ORD',fremen:'FRE',spacing_guild:'SG'})[d.office],xp:0,cost:'0 / 7d',xpType:'pol',executionStatus:'world-trade-controller'}))].flatMap(decision=>decision.office==='BG'&&decision.id!=='BG-01'?[decision,{...decision,id:decision.id.replace('BG-','NF-'),office:'NF',copiedFrom:decision.id,title:decision.title.replaceAll('Sisterhood','Church'),effect:decision.effect.replaceAll('Sisterhood','Church')}]:[decision]).concat(CLAN_FAITH_DECISIONS.map(d=>({...d,office:d.office==='muad_dib'?'NF':'BG',cost:'0 / 24h',xpType:'pol',executionStatus:'clan-faith-controller'}))).concat(HOUSE_FAITH_DECISIONS.map(d=>({...d,office:({atreides:'ATR',harkonnen:'HAR',corrino:'COR',ordos:'ORD',fremen:'FRE'})[d.office],xpType:'pol'}))).map(decision=>Object.freeze({...decision,...(naibDecision(decision.id)?{...naibDecision(decision.id),executionStatus:'naib-council-controller'}:{}),...POLITICAL_DECISION_CATALOGUE.find(d=>d.id===decision.id),...FAITH_BLESSING_CATALOGUE.find(d=>d.id===decision.id),cooldownMs:FAITH_BLESSING_CATALOGUE.find(d=>d.id===decision.id)?.cooldownMs??POLITICAL_DECISION_CATALOGUE.find(d=>d.id===decision.id)?.cooldownMs??decisionCooldownMs(decision)}));
