let channel, sequence=0
const pending=new Map()
export function send(message){channel.postMessage(JSON.stringify(message))}
export function connect(start){
  window.addEventListener('message',event=>{
    if(channel||event.ports.length!==1)return
    channel=event.ports[0]
    channel.onmessage=({data})=>{
      const {id,status,text}=JSON.parse(data)
      const reply=pending.get(id)
      if(!reply)return
      pending.delete(id)
      reply(new Response(text,{status,headers:{'Content-Type':'application/json'}}))
    }
    start(JSON.parse(event.data))
  })
}
const original=window.fetch.bind(window)
window.fetch=async(path,opts={})=>{
  if(typeof path!=='string'||!path.startsWith('/api/'))return original(path,opts)
  // The Android client obtains a fresh antiforgery token for each mutation.
  if(path==='/api/auth/csrf')return Promise.resolve(new Response('{}'))
  const method=opts.method||'GET'
  let upload
  if(opts.body instanceof FormData){
    const file=opts.body.get('file')
    if(!file||file.size>2097152)throw new Error('Ảnh tối đa 2 MB.')
    const photo=await new Promise((resolve,reject)=>{
      const reader=new FileReader()
      reader.onload=()=>resolve(reader.result.split(',')[1])
      reader.onerror=()=>reject(new Error('Không đọc được ảnh.'))
      reader.readAsDataURL(file)
    })
    upload={photo,mime:file.type}
  }
  const key=new Headers(opts.headers).get('Idempotency-Key')
  return new Promise((resolve,reject)=>{
    const id=++sequence
    const abort=()=>{pending.delete(id);reject(new DOMException('Aborted','AbortError'))}
    if(opts.signal?.aborted)return abort()
    opts.signal?.addEventListener('abort',abort,{once:true})
    pending.set(id,res=>{opts.signal?.removeEventListener('abort',abort);resolve(res)})
    send({action:'request',id,method,path,key,body:upload?null:opts.body||null,...upload})
  })
}
window.print=()=>send({action:'print'})
const click=HTMLAnchorElement.prototype.click
HTMLAnchorElement.prototype.click=async function(){
  if(this.download&&this.href.startsWith('blob:')){
    const blob=await (await original(this.href)).blob()
    send({action:'invoice',name:this.download,text:await blob.text()})
  }else click.call(this)
}
document.addEventListener('click',event=>{
  const link=event.target.closest('a')
  if(!link)return
  event.preventDefault()
  if(link.pathname==='/templates/nhap-kho-mau.xlsx')send({action:'template'})
  else if(link.pathname.match(/^\/api\/ticket-aftercare\/tickets\/\d+\/messages\/\d+\/image$/)){
    const modal=document.createElement('dialog')
    const img=document.createElement('img')
    img.src=link.pathname
    img.style='max-width:94vw;max-height:80vh'
    modal.append(img)
    modal.onclick=()=>modal.close()
    modal.onclose=()=>modal.remove()
    document.body.append(modal)
    modal.showModal()
  }else if(link.protocol==='https:'&&link.origin!==location.origin)send({action:'external',url:link.href})
})
