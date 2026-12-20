
// NTE_CHALLENGE_AVATARS_152 — read only the public avatar fields of known room members.
export async function loadChallengeAvatarPhotos(ids){
 if(!Array.isArray(ids)||ids.length<1||ids.length>4||ids.some(id=>!validId(id)))throw Error('Invalid room members');
 const {db}=services();
 const refs=[...new Set(ids)].map(uid=>db.collection('playerProfiles').doc(uid));
 const docs=await db.getAll(...refs,{fieldMask:['userId','photoUrl']});
 return Object.fromEntries(docs.filter(d=>d.exists&&d.get('userId')===d.id).map(d=>[d.id,d.get('photoUrl')??null]));
}
