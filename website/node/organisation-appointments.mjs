// Owner-approved migration roster. Names resolve existing identities; this catalogue grants nothing at request time.
export const MIGRATION_APPOINTMENTS=[
 ['unimatrix999','organisation','dunerealms','owner_ceo'],
 ...['grmacken','richwjr','mr_blueray'].map(user=>[user,'organisation','dunerealms','executive']),
 ['mr_blueray','department','community_operations','department_head'],
 ['richwjr','department','dunerealms_operations','department_head'],
 ['mr_blueray','branch','customer_support','branch_lead'],
 ['yooshi','branch','sales_accounts','branch_lead'],
 ['mr_blueray','branch','content_creative','branch_lead'],
 ['racoonvibz','branch','news_media','branch_lead'],
 ['richwjr','branch','trust_safety','branch_lead'],
 ['grmacken','branch','it_operations','branch_lead'],
 ['unimatrix999','branch','engineering','branch_lead'],
 ['grmacken','branch','people_operations','branch_lead'],
 ['unimatrix999','branch','legal_compliance','branch_lead'],
 ...['am_mk','larry7517'].map(user=>[user,'branch','customer_support','officer']),
 ['tyrario1703','branch','sales_accounts','officer'],
 ...['halobeau143','racoonvibz','the_game_lordyt'].map(user=>[user,'branch','content_creative','officer']),
 ['mustafaje','branch','news_media','officer'],
 ...['halobeau143','s_oio_s','bedrock_s73ffupk7hx','yooshi'].map(user=>[user,'branch','trust_safety','officer'])
].map(([username,scopeType,scopeKey,role])=>({username,scopeType,scopeKey,role}));
export const EXECUTIVE_TITLES={unimatrix999:'Owner & CEO',grmacken:'Chief Technology Officer',richwjr:'Chief Operating Officer',mr_blueray:'Chief Community Officer'};
