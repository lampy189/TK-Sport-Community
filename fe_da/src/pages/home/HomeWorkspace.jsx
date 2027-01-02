import CounterTicketSales from "../sessions/CounterTicketSales";
import OperationalExceptions from '../payment/OperationalExceptions';
import { PolicyPage, BusinessReportPage } from '../operations/BusinessConsole';
import TechnicalPage from '../operations/TechnicalPage';
import RevenuePage from "../revenue/RevenuePage";
import OperationsPage from '../operations/OperationsPage';
import AccessPage from '../operations/AccessPage';
import InvitationsView from '../player/InvitationsView';
import MessagesPage from "../messages/MessagesPage";
import SkillReviews from "../skill/SkillReviews";
import TicketOperations from "../payment/TicketOperations";
import AssessmentPage from "../skill/AssessmentPage";
import GoodsPaymentPage from "../payment/GoodsPaymentPage";
import SectionLayout from "../../components/layout/SectionLayout";
import CourtRentalView from "../../components/CourtRentalView";
import { BrowseSessionsView } from "../../components/BrowseSessionsView";
import { SessionDetailView } from "../../components/SessionDetailView";
import CheckInPage from "../payment/CheckInPage";
import SkillProfileView from "../../components/SkillProfileView";
import PersonalProfileView from "../../components/PersonalProfileView";
import { CommunityView } from "../../components/CommunityView";
import PaymentPage from "../payment/PaymentPage";
import StockPage from "../stock/StockPage";
import RefereeSuppliesView from "../stock/RefereeSuppliesView";
import StorePage from "../store/StorePage";
import SessionManagementPage from "../sessions/SessionManagementPage";
import ShiftsPage from "../sessions/ShiftsPage";
import { Construction, ArrowLeft } from "lucide-react";
import { LateEntryManagement, LateEntryOffers, LateEntryPurchase } from '../late-entry/LateEntrySales';

export default function HomeWorkspace({
  role,
  active,
  user,
  preview,
  sessionId,
  onSelectSession,
  onOpen,
  onPayment,
  onLogin,
  initialSport = "ALL",
  initialSurveySportId,
  onBrowseSport,
  assessmentDirty,
}) {
  if (!preview && ((role === 'manager' && ['Chia ca', 'Phân công nhân sự'].includes(active)) || (['referee', 'staff'].includes(role) && ['Ca của tôi', 'Phân công'].includes(active)))) return <ShiftsPage role={role} user={user} />;
  if (!preview && role === 'system-admin' && ['Cấu hình kỹ thuật','Sự cố'].includes(active)) return <TechnicalPage key={active} incidentsOnly={active === 'Sự cố'} />;
  if (!preview && ['owner','manager'].includes(role) && active === 'Chính sách & giá') return <PolicyPage role={role} user={user} />;
  if (!preview && ['owner','manager','staff'].includes(role) && active === 'Báo cáo tổng hợp') return <BusinessReportPage />;
  if (preview && import.meta.env.DEV && import.meta.env.VITE_PAYMENT_MODE === 'demo'
    && role === 'player' && ['Thanh toán', 'Vé của tôi'].includes(active))
    return <PaymentPage key={new URLSearchParams(window.location.search).get('orderId') || 'tickets'} initialView={new URLSearchParams(window.location.search).has('orderId') || active === 'Thanh toán' ? 'payment' : 'tickets'} />;
  if (!preview && role === 'manager' && active === 'Vé giờ lẻ') return <LateEntryManagement role={role}/>;
  if (!preview && ["owner", "manager"].includes(role) && ["Kinh doanh", "Thống kê doanh số"].includes(active)) return <RevenuePage role={role} />;
  if (!preview && ["staff","manager","owner"].includes(role) && active === "Ngoại lệ vận hành") return <OperationalExceptions role={role}/>;
  if (!preview && ((role === 'owner' && active === 'Cơ sở, sân và nhân sự') || (role === 'manager' && active === 'Cơ sở & sân')))
    return <OperationsPage role={role} />;
  if (!preview && role === 'manager' && active === 'Quản lý buổi chơi') return <SessionManagementPage />;
  if (!preview && ['owner', 'manager', 'system-admin'].includes(role) && ['Bổ nhiệm quản lý', 'Phê duyệt nhân sự', 'Tài khoản & truy cập', 'Bàn giao hỗ trợ'].includes(active)) return <AccessPage role={role} user={user} />;
  if (!preview && role === 'player' && ['Thông báo', 'Tin nhắn', 'Lời mời buổi chơi'].includes(active)) {
    const invitations = active === 'Lời mời buổi chơi';
    return <section className="player-inbox">
      <nav aria-label="Mục thông báo" className="messages-sections">
        <button aria-pressed={!invitations} onClick={() => onOpen('Thông báo')}>Tất cả</button>
        <button aria-pressed={invitations} onClick={() => onOpen('Lời mời buổi chơi')}>Lời mời buổi chơi</button>
      </nav>
      {invitations ? <InvitationsView user={user} onPayment={onPayment} onSelectSession={onSelectSession} />
        : <MessagesPage embedded onOpen={onOpen} role={role} />}
    </section>;
  }
  if ((active === "Thông báo" || active === "Tin nhắn") && role !== "guest") return <MessagesPage preview={preview} onOpen={onOpen} role={role} />;
  if (!preview && ["referee", "manager"].includes(role) && active === "Khiếu nại đánh giá") return <SkillReviews role={role} />;
  if (!preview && role === "referee" && active === "Đánh giá kỹ năng") return <AssessmentPage dirtyRef={assessmentDirty} />;
  if (!preview && role === "staff") {
    if (active === "Bán vé tại quầy") return <CounterTicketSales />;
    if (active === "Bán hàng")
      return <StorePage role="staff" onOpenOrders={orderId => onOpen("Xử lý đơn hàng", orderId)} />;
    if (active === "Xử lý đơn hàng") {
      const orderId = new URLSearchParams(window.location.search).get("goodsOrderId");
      return <GoodsPaymentPage key={orderId ?? "list"} initialOrderId={orderId} />;
    }
  }
  if (!preview && ["referee", "manager"].includes(role) && active === "Điểm danh") return <CheckInPage managerOnly={role === 'manager'} />;
  if (!preview && role === "referee" && active === "Vật tư buổi chơi") return <RefereeSuppliesView />;
  if (!preview && ["player", "guest"].includes(role)) {
    if (active === "Vé giờ lẻ")
      return sessionId
        ? <LateEntryPurchase key={sessionId} sessionId={sessionId} user={user} onLogin={onLogin}
            onPayment={onPayment} onBack={() => onOpen("Vé giờ lẻ")} />
        : <LateEntryOffers user={user} onSelectSession={id => onOpen("Vé giờ lẻ", id)} />;
    if (active === "Đặt sân") return <CourtRentalView user={user} onLogin={onLogin} onPayment={onPayment} />;
    if (active === "Xé vé")
      return (
        <BrowseSessionsView
          onPayment={onPayment}
          onLogin={onLogin}
          key={initialSport}
          initialSport={initialSport}
          user={user}
          onSelectSession={onSelectSession}
          onMoreOngoing={() => onOpen("Vé giờ lẻ")}
          onSelectOngoing={id => onOpen("Vé giờ lẻ", id)}
          onNavigate={(view) => {
            if (view === "tickets") {
              if (role === "guest") onLogin?.();
              else onOpen("Vé của tôi");
            } else if (view === "skills") {
              if (role === "guest") onLogin?.();
              else onOpen("Hồ sơ kỹ năng");
            } else {
              onOpen("Xé vé");
            }
          }}
        />
      );
    if (active === "Chi tiết buổi chơi")
      return (
        <SessionDetailView
          key={sessionId}
          sessionId={sessionId}
          user={user}
          onBack={() => onOpen("Xé vé")}
          onPayment={onPayment}
          onOpenLogin={onLogin}
          onOpenInitialSurvey={(sportId) =>
            role === "guest" ? onLogin?.() : onOpen("Hồ sơ kỹ năng", sportId)
          }
          onOpenCommunity={() =>
            role === "guest" ? onLogin?.() : onOpen("Cộng đồng")
          }
        />
      );
    if (role === "player" && active === "Hồ sơ cá nhân")
      return (
        <PersonalProfileView
          user={user}
          onNavigateSkill={() => onOpen("Hồ sơ kỹ năng")}
          onNavigateCommunity={() => onOpen("Cộng đồng")}
        />
      );
    if (role === "player" && active === "Cửa hàng")
      return <StorePage role="player" user={user} />;
    if (role === "player" && active === "Hồ sơ kỹ năng")
      return (
        <SkillProfileView
          key={initialSurveySportId ?? "overview"}
          initialSurveySportId={initialSurveySportId}
          user={user}
          onBrowseSport={(sport) => {
            if (onBrowseSport) onBrowseSport(sport);
            else onOpen("Xé vé");
          }}
        />
      );
    if (role === "player" && active === "Cộng đồng")
      return (
        <CommunityView
          user={user}
        />
      );
    if (role === "player" && ["Thanh toán", "Vé của tôi"].includes(active))
      return (
        <PaymentPage
          onBrowse={() => onOpen("Xé vé")}
          key={new URLSearchParams(window.location.search).get("orderId") || "tickets"}
          initialView={new URLSearchParams(window.location.search).has("orderId") || active === "Thanh toán" ? "payment" : "tickets"}
        />
      );
  }
  if (
    !preview &&
    ["staff", "manager", "owner"].includes(role) &&
    ["Thanh toán", "Sự cố", "Sự cố sân", "Đổi & hoàn vé"].includes(active)
  )
    return <TicketOperations role={role} key={active} initialTab={["Sự cố", "Sự cố sân"].includes(active) ? "issues" : active === "Đổi & hoàn vé" ? "changes" : "reviews"} />;
  if (!preview && ["staff", "manager"].includes(role) && active === "Kho & vật tư")
    return <StockPage role={role} />;
  return (
    <SectionLayout
      title={active}
      description="Không gian chức năng theo vai trò của bạn."
    >
      <div className="module-placeholder" role="status">
        <span className="state-icon">
          <Construction size={28} />
        </span>
        <span className="eyebrow">ĐANG HOÀN THIỆN</span>
        <h3>Không gian mới đang được chuẩn bị</h3>
        <p>
          {active} chưa được triển khai. Hẹn gặp bạn khi tính năng sẵn sàng.
        </p>
        <button
          className="button button-secondary"
          onClick={() => onOpen("overview")}
        >
          <ArrowLeft size={16} /> Về trang chủ
        </button>
      </div>
    </SectionLayout>
  );
}
