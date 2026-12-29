// The frontend checkout is a read-only source. Only the Android bundle is written.
import { resolve, dirname } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { copyFile, writeFile } from 'node:fs/promises'
const here=dirname(fileURLToPath(import.meta.url))
const web=resolve(here,'../../fe_da')
const out=resolve(here,'../app/src/main/assets/staff')
const {build}=await import(pathToFileURL(resolve(web,'node_modules/vite/dist/node/index.js')))
const result=await build({
  configFile:false,root:here,publicDir:false,envDir:false,
  resolve:{alias:{'@web':resolve(web,'src').replaceAll('\\','/'),react:resolve(web,'node_modules/react').replaceAll('\\','/'),'react-dom':resolve(web,'node_modules/react-dom').replaceAll('\\','/')}},
  define:{'process.env.NODE_ENV':'"production"'},
  build:{write:false,target:'chrome105',cssCodeSplit:false,lib:{entry:resolve(here,'main.jsx'),name:'TKStaff',fileName:'staff',cssFileName:'staff',formats:['iife']},
    rolldownOptions:{output:{codeSplitting:false}}}
})
for(const file of [result].flat().flatMap(r=>r.output)){
  if(file.type==='chunk')await writeFile(resolve(out,'staff.js'),file.code)
  else if(file.fileName.endsWith('.css'))await writeFile(resolve(out,'staff.css'),file.source)
  else await writeFile(resolve(out,file.fileName),file.source)
}
await copyFile(resolve(web,'public/templates/nhap-kho-mau.xlsx'),resolve(out,'template.xlsx'))
