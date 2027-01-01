// English, original roleplay narration. Presentation only: objective, rewards
// and eligibility always come from the current signed mission definition.
const voices=Object.freeze({
 thufir_hawat:['A report is only as sound as its evidence.','Your reasoning stands on verified facts.','Another assignment awaits your careful judgement.'],
 piter_de_vries:['Precision is more useful than a rumour.','The record leaves no room for speculation.','Consider the next exercise with equal care.'],
 hasimir_fenring:['A capable envoy chooses clarity over ceremony.','Your dispatch has been properly accounted for.','The court has another matter for an attentive traveller.'],
 roma_atani:['Every sound transaction begins with a reliable record.','The account now balances. Well done.','Let us examine the next opportunity.'],
 stilgar:['Water and duty are both precious to the sietch.','Your contribution has been recognised by the sietch.','There is another duty when you are ready.'],
 liet_kynes:['Look closely at what the desert can teach.','You have observed the land with care.','The next lesson will build on what you have learned.'],
 chani:['The desert asks for patience and attention.','You have returned with proof of your own work.','Come, there is more to learn beyond the dunes.'],
 shadout_mapes:['A household survives through careful preparation.','The provisions are recorded. The work of your hands matters.','Our next task will put those supplies to good use.'],
 gurney_halleck:['Keep your equipment ready and your promises clear.','You have earned this reward honestly.','When you are ready, review the next duty.'],
 duncan_idaho:['A duty is measured by what you actually complete.','Your service is recorded. Well done.','A new assignment is waiting for your decision.'],
 jessica_atreides:['Listen closely before you make a promise.','Your judgement has been recorded without embellishment.','The Sisterhood has another lesson, should you accept it.'],
 gaius_helen_mohiam:['Consider the meaning of every word.','Your completed exercise has been acknowledged.','Proceed only when you understand the next lesson.'],
 alia_atreides:['A faithful promise is worth only what is freely given.','Your verified service has been recognised.','The next duty is yours to consider.'],
 guild_navigator:['A confirmed passage begins with a clear destination.','The Guild acknowledges your verified delivery.','Review the next route when you are ready.'],
 edric:['Only a confirmed manifest belongs in the Guild record.','Your route is accounted for.','A new passage assignment may be available.'],
 esmar_tuek:['A promise of cargo is not a completed delivery.','Your receipt speaks for itself.','There is another assignment, if you choose it.'],
 staban_tuek:['The destination must acknowledge what it receives.','The delivery has been accounted for.','Choose your next assignment carefully.'],
 imperial_attendant:['The Imperial register records decisions, not intentions.','Your verified decision has entered the register.','Review the remaining eligible duties.']
});
const officeVoice={emperor:'imperial_attendant',atreides:'thufir_hawat',harkonnen:'piter_de_vries',corrino:'hasimir_fenring',ordos:'roma_atani',veiled_concord:'jessica_atreides',muad_dib:'alia_atreides',spacing_guild:'guild_navigator',clan_delegate:'duncan_idaho'};
// Contact routing is presentation, not an alteration to an already issued QUEST key.
const branchContact={clan:'duncan_idaho',company:'roma_atani',guild:'edric',smugglers:'esmar_tuek','faith-sisterhood':'gaius_helen_mohiam','faith-church':'alia_atreides','spice-harvesting':'guild_navigator','bounty-jobs':'gurney_halleck','war-service':'gurney_halleck','spice-upgrading':'esmar_tuek',elytra:'esmar_tuek',rd:'gurney_halleck',repeatables:'gurney_halleck'};
export const polQuestContact=d=>branchContact[d.branch]||d.issuer||'gurney_halleck';
export function polQuestDialogue(d){const voice=voices[polQuestContact(d)]||voices.gurney_halleck;return Object.freeze({version:1,introduction:`${voice[0]} I have a mission for you: ${d.title}.`,context:d.objective||'Complete the current verified objective.',turnIn:`${voice[1]} Your work on ${d.title} can now be reviewed.`,next:voice[2]});}
export function polDecisionDialogue(d){const voice=voices[officeVoice[d.office]]||voices.imperial_attendant;return Object.freeze({version:1,introduction:`${voice[0]} Consider ${d.title}.`,context:d.effect||'Review the current eligible decision, its exact parameters and funding before confirming.',turnIn:`${voice[1]} The register will retain the signed result of ${d.title}.`,next:voice[2]});}
