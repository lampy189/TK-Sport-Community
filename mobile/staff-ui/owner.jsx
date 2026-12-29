import React, {useState,useEffect} from 'react'
import Revenue from '@web/pages/revenue/RevenuePage'
import {BusinessReportPage,PolicyPage,ApprovalHub} from '@web/pages/operations/BusinessConsole'
import Operations from '@web/pages/operations/OperationsPage'
import Tickets from '@web/pages/payment/TicketOperations'
import Exceptions from '@web/pages/payment/OperationalExceptions'
import Access from '@web/pages/operations/AccessPage'
import Messages from '@web/pages/messages/MessagesPage'
import Dashboard from '@web/pages/operations/RuntimeDashboard'
import SportCenterBadge from '@web/pages/revenue/SportCenterBadge'
import {send} from './transport'

// Ordered like OwnerActivity.PAGES. The two ticket entry points open different tabs.
const pages=[Revenue,BusinessReportPage,Operations,Tickets,Exceptions,Tickets,PolicyPage,Access,ApprovalHub,Messages]
export default function OwnerPage({page,user,refunds}){
  const [version,setVersion]=useState(0)
  useEffect(()=>{
    const refresh=()=>setVersion(v=>v+1)
    window.addEventListener('owner-refresh',refresh)
    return ()=>window.removeEventListener('owner-refresh',refresh)
  },[])
  useEffect(()=>{
    // Use the actual column headers when showing a report row as a card.
    const root=document.getElementById('root')
    let lastForm
    const adapt=()=>{
      for(const table of root.querySelectorAll('.business-table table')){
        const headers=Array.from(table.querySelectorAll('thead th'),th=>th.textContent)
        for(const row of table.querySelectorAll('tbody tr')){
          if(row.cells.length===headers.length)
            Array.from(row.cells).forEach((cell,i)=>{cell.dataset.heading=headers[i]})
        }
      }
      const form=page===6&&root.querySelector('.ops-page > form.ops-form')
      if(form&&form!==lastForm)form.scrollIntoView({block:'start'})
      lastForm=form
    }
    const observer=new MutationObserver(adapt)
    observer.observe(root,{childList:true,subtree:true})
    adapt()
    return ()=>observer.disconnect()
  },[page])
  const Page=pages[page]
  return <>
    <SportCenterBadge inline/>
    {page===0&&<Dashboard role="owner"/>}
    <Page key={version} role="owner" user={user}
      initialTab={page===3?(refunds?'refunds':'changes'):'issues'}
      onOpen={name=>send({action:'ownerDetail',name})}/>
  </>
}
