export async function shopAccountProfile(db,userId,client){
 if(client!=='oscommerce')return {};
 const contact=await db.prepare('SELECT address,verified_at FROM site_contact_emails WHERE user_id=?').bind(userId).first();
 return {email:contact?.verified_at?contact.address:null,emailVerified:!!contact?.verified_at};
}
