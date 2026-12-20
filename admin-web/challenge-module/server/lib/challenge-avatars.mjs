// Return only bounded display images. No UID, email, token or private profile is returned.
export function safeAvatar(value) {
 if(typeof value!=='string')return null;
 const photo=value.trim();
 if(!photo||photo.length>65000)return null;
 if(/^data:image\/(?:jpeg|png|webp);base64,[A-Za-z0-9+/]+={0,2}$/.test(photo))return photo;
 if(photo.length>2048)return null;
 try {
  const u=new URL(photo),host=u.hostname.toLowerCase();
  if(u.protocol==='https:'&&!u.username&&!u.password&&(!u.port||u.port==='443')&&
    (host==='googleusercontent.com'||host.endsWith('.googleusercontent.com')||host==='ggpht.com'||host.endsWith('.ggpht.com')))return photo;
 } catch{}
 return null;
}
export function roomAvatars(players, profiles){
 return Object.fromEntries(players.slice(0,4).flatMap(p=>{
  const photo=safeAvatar(Object.hasOwn(profiles,p.uid)?profiles[p.uid]:null);
  return photo?[[p.color,photo]]:[];
 }));
}
