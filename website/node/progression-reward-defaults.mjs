// Configurable Alpha XP defaults. No automatic DM issuance: monetary rewards
// require a separately funded, approved reward configuration and delivery adapter.
const XP={
 a:[100,100,150,150,250],b:[200,150,200,200,500,1000,2000],
 c:[100,250,500,1000,2000,4000,6000,9000],
 d:[200,250,300,300,500,1500,2500],e:[250,500,1000,2000,4000,300,500],
 f:[150,100,250,500,1000,2000,2500],g:[150,250,400,500,700],
 h:[300,350,500,750,1250,2000,2500,3500],i:[300,500,500,1000,1500,2500,5000]
};
export function defaultQuestXP(definition,index){
 if(definition.branch==='acquisitions')return definition.metric==='acquired-company'?[750,1750,3500][index]:[1000,3000,6000][index];
 const result=XP[definition.branch]?.[index];if(!Number.isSafeInteger(result))throw Error('Missing Alpha reward default');return result;
}
