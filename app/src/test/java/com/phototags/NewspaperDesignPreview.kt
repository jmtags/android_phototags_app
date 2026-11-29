package com.phototags

import java.io.File
import java.util.Base64

/** Host-only contact sheet of the same page elements consumed by the Android renderer. */
internal object NewspaperDesignPreview {
    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
    private fun box(f: NewspaperLayout.Frame) = "[${f.left},${f.top},${f.right},${f.bottom}]"
    fun export(zodiac: NewspaperZodiac? = null, brandingName: String? = null,
               customize: ((NewspaperAdminLayout) -> NewspaperAdminLayout)? = null) {
        val pages = NewspaperTemplate.entries.flatMap { template ->
            (1..4).map { count ->
                val design = if (customize == null) NewspaperPageDesign.elements(template, count, "NOVEMBER 25, 2026", zodiac, brandingName)
                    else customize(NewspaperAdminLayout.create(template, count)).elements("NOVEMBER 25, 2026", zodiac, brandingName)
                val elements = design.map { e ->
                    when (e) {
                        is NewspaperPageDesign.Text -> "[\"text\",${quote(e.value)},${e.x},${e.baseline},${e.width},${e.size},${quote(e.font.name)},${e.centered}]"
                        is NewspaperPageDesign.Paragraph -> "[\"paragraph\",${quote(e.value)},${box(e.box)},${e.size}]"
                        is NewspaperPageDesign.Rule -> "[\"rule\",${e.x},${e.y},${e.right},${e.weight}]"
                        is NewspaperPageDesign.Border -> "[\"border\",${box(e.box)},${e.weight}]"
                        is NewspaperPageDesign.Masthead -> "[\"masthead\",${quote(e.template.name)},${box(e.crop)},${box(e.box)}]"
                        is NewspaperPageDesign.Photo -> "[\"photo\",${e.index},${box(e.box)},${quote(e.caption)}]"
                        is NewspaperPageDesign.Star -> "[\"star\",${e.x},${e.y},${e.radius}]"
                        is NewspaperPageDesign.ZodiacIcon -> "[\"zodiac\",${quote(NewspaperZodiacArtwork.path(e.animal))},${box(e.box)}]"
                    }
                }
                "{\"template\":${quote(template.name)},\"name\":${quote(template.displayName)},\"count\":$count,\"elements\":[${elements.joinToString(",")}]}"
            }
        }.joinToString(",")
        val assets = NewspaperTemplate.entries.joinToString(",") { template ->
            val png = File("src/main/res/drawable-nodpi/${template.assetName}").readBytes()
            quote(template.name) + ":" + quote("data:image/png;base64," + Base64.getEncoder().encodeToString(png))
        }
        val suffix = (if (brandingName == null) "" else "-branded") + (if (customize == null) "" else "-custom")
        val file = File("build/reports/newspaper/${if (zodiac == null) "a4-layouts" else "zodiac-${zodiac.name.lowercase()}"}$suffix.html").apply { parentFile.mkdirs() }
        file.writeText("""<!doctype html><meta charset="utf-8"><title>PhotoTags A4 design review</title>
<style>body{margin:20px;background:#ccc;font:16px Arial}.gallery{display:grid;grid-template-columns:repeat(4,620px);gap:20px}.page h3{margin:8px 0}canvas{display:block;background:white;width:620px}body.focus .gallery{display:block}body.focus canvas{width:1000px}</style>
<div class="gallery"></div><pre id="checks"></pre><script>
const pages=[$pages], sources={$assets}, params=new URLSearchParams(location.search), warnings=[];
const font=(size,kind)=>((kind==='BOLD')?'bold ':(kind==='ITALIC')?'italic ':'')+size+'px '+(kind==='SANS'?'Arial':'Georgia');
function wrap(ctx,s,width){let lines=[],line='';for(const word of s.split(/\s+/)){const n=line?line+' '+word:word;if(line&&ctx.measureText(n).width>width){lines.push(line);line=word}else line=n}if(line)lines.push(line);return lines}
function text(ctx,s,x,y,width,size,kind,center){ctx.font=font(size,kind);const m=ctx.measureText(s).width;if(m>width)size*=width/m;ctx.font=font(size,kind);ctx.textAlign=center?'center':'left';ctx.fillText(s,center?x+width/2:x,y)}
Promise.all(Object.entries(sources).map(([id,src])=>new Promise(resolve=>{const image=new Image;image.onload=()=>resolve([id,image]);image.src=src}))).then(loaded=>{
const images=Object.fromEntries(loaded), focus=params.get('template');if(focus)document.body.className='focus';
for(const p of pages){if(focus&&(p.template!==focus||p.count!==Number(params.get('count')||4)))continue;
const card=document.createElement('div');card.className='page';card.innerHTML='<h3>'+p.name+' / '+p.count+' shot(s)</h3>';
const c=document.createElement('canvas');c.width=focus?1240:620;c.height=Math.round(c.width*3508/2480);card.append(c);document.querySelector('.gallery').append(card);const ctx=c.getContext('2d');ctx.scale(c.width/2480,c.height/3508);ctx.fillStyle='#fff';ctx.fillRect(0,0,2480,3508);
for(const e of p.elements){ctx.save();ctx.fillStyle='#000';ctx.strokeStyle='#000';ctx.textAlign='left';
switch(e[0]){
case 'zodiac':{const b=e[2];ctx.translate(b[0],b[1]);ctx.scale((b[2]-b[0])/100,(b[3]-b[1])/100);ctx.lineWidth=3;ctx.lineCap='round';ctx.lineJoin='round';ctx.stroke(new Path2D(e[1]));break}
case 'text':text(ctx,...e.slice(1));break;
case 'paragraph':{const b=e[2],w=b[2]-b[0],h=b[3]-b[1];let size=e[3],lines;while(true){ctx.font=font(size,'SERIF');lines=wrap(ctx,e[1],w);if(lines.length*size*1.32<=h||size<=18)break;size--}if(lines.length*size*1.32>h)warnings.push(p.template+'/'+p.count+' paragraph overflow');ctx.beginPath();ctx.rect(b[0],b[1],w,h);ctx.clip();lines.forEach((line,i)=>ctx.fillText(line,b[0],b[1]+size+i*size*1.32));break}
case 'rule':ctx.lineWidth=e[4];ctx.beginPath();ctx.moveTo(e[1],e[2]);ctx.lineTo(e[3],e[2]);ctx.stroke();break;
case 'border':{const b=e[1];ctx.lineWidth=e[2];ctx.strokeRect(b[0],b[1],b[2]-b[0],b[3]-b[1]);break}
case 'masthead':{const a=e[2],b=e[3];ctx.drawImage(images[e[1]],a[0],a[1],a[2]-a[0],a[3]-a[1],b[0],b[1],b[2]-b[0],b[3]-b[1]);break}
case 'photo':{const b=e[2],w=b[2]-b[0],h=b[3]-b[1];const gradient=ctx.createLinearGradient(b[0],b[1],b[2],b[3]);gradient.addColorStop(0,'#e5e3df');gradient.addColorStop(1,'#bcbab6');ctx.fillStyle=gradient;ctx.fillRect(b[0],b[1],w,h);ctx.fillStyle='#555';text(ctx,'PHOTO '+(e[1]+1),b[0],b[1]+h/2,w,100,'SANS',true);ctx.fillStyle='#000';ctx.lineWidth=5;ctx.strokeRect(b[0],b[1],w,h+72);ctx.beginPath();ctx.moveTo(b[0],b[3]);ctx.lineTo(b[2],b[3]);ctx.stroke();text(ctx,e[3],b[0]+18,b[3]+48,w-36,35,'SANS',false);break}
case 'star':ctx.beginPath();for(let i=0;i<10;i++){let a=-Math.PI/2+i*Math.PI/5,r=e[3]*(i%2?.43:1),x=e[1]+Math.cos(a)*r,y=e[2]+Math.sin(a)*r;if(i===0)ctx.moveTo(x,y);else ctx.lineTo(x,y)}ctx.closePath();ctx.fill();break;
}ctx.restore()}
}document.querySelector('#checks').textContent=JSON.stringify({pages:document.querySelectorAll('canvas').length,warnings});document.body.dataset.ready='true';
});</script>""")
    }
}
