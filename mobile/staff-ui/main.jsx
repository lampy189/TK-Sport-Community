import React from 'react'
import { createRoot } from 'react-dom/client'
import '@web/index.css'
import Shifts from '@web/pages/sessions/ShiftsPage'
import Store from '@web/pages/store/StorePage'
import Orders from '@web/pages/payment/GoodsPaymentPage'
import Stock from '@web/pages/stock/StockPage'
import Exceptions from '@web/pages/payment/OperationalExceptions'
import Issues from '@web/pages/payment/TicketOperations'
import Revenue from '@web/pages/revenue/RevenuePage'
import { BusinessReportPage } from '@web/pages/operations/BusinessConsole'
import Messages from '@web/pages/messages/MessagesPage'
import Overview from '@web/pages/operations/OperationsOverview'
import Sessions from '@web/pages/sessions/SessionManagementPage'
import CheckIn from '@web/pages/payment/CheckInPage'
import { LateEntryManagement } from '@web/pages/late-entry/LateEntrySales'
import Setup from '@web/pages/operations/OperationsPage'
import Access from '@web/pages/operations/AccessPage'
import Reviews from '@web/pages/skill/SkillReviews'
import { PolicyPage } from '@web/pages/operations/BusinessConsole'
import OwnerPage from './owner'
import './mobile.css'
import { connect, send } from './transport'

const pages=[Shifts,Store,Orders,Stock,Exceptions,Issues,Revenue,BusinessReportPage,Messages]
// Matches the native ManagerActivity menu.
const managerPages=[Overview,Sessions,Shifts,CheckIn,LateEntryManagement,Setup,Access,Reviews,Reviews,
  Issues,Issues,Issues,Exceptions,Stock,PolicyPage,Revenue,BusinessReportPage,Messages]
class Boundary extends React.Component {
  state={failed:false}
  static getDerivedStateFromError(){return {failed:true}}
  render(){return this.state.failed?<p role="alert">Không hiển thị được dữ liệu. Hãy quay lại và mở lại chức năng.</p>:this.props.children}
}
connect(({page,user,order,refunds})=>{
  if(user.role==='Owner'){
    document.body.classList.add('owner')
    createRoot(document.getElementById('root')).render(<Boundary>
      <OwnerPage page={page} user={user} refunds={refunds}/>
    </Boundary>)
    return
  }
  const manager=user.role==='Manager'
  const Page=(manager?managerPages:pages)[page]
  if(manager)document.body.classList.add('manager')
  const options=manager?{role:'manager',managerOnly:true,kind:page===7?'exceptions':'appeals',
    initialTab:page===10?'changes':page===11?'reviews':'issues'}:{role:'staff',initialTab:'issues'}
  createRoot(document.getElementById('root')).render(<Boundary>
    <Page {...options} user={user} initialOrderId={order||undefined}
      onOpenOrders={id=>send({action:'orders',id})}
      onOpen={name=>{if(manager&&name==='Phê duyệt nhân sự')send({action:'personnel'});else if(name==='Ca của tôi')send({action:'shifts'})}}/>
  </Boundary>)
})
