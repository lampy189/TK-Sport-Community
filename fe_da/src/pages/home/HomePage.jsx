import SportCenterBadge from "../revenue/SportCenterBadge";
import { useEffect, useLayoutEffect, useRef, useState } from "react";

import HomeLayout from "../../layouts/HomeLayout";
import { roleHomeConfig } from "../../config/roleHomeConfig";
import HomeOverview from "./HomeOverview";
import OperationsOverview from '../operations/OperationsOverview';
import HomeWorkspace from "./HomeWorkspace";
import GuestLayout from "../../components/layout/GuestLayout";
import GuestHome from "./GuestHome";
import PlayerLayout from "../../components/layout/PlayerLayout";
import PlayerHome from "./PlayerHome";
import PlayerChatbot from "../../components/PlayerChatbot";

function restoreWorkspace(role, active) {
  if (active === "Đặt vé lẻ") return "Vé giờ lẻ";
  if (active === "Lịch social") return "Xé vé";
  if (role === "staff" && active === "Thống kê doanh số") return "Báo cáo tổng hợp";
  if (role === "owner" && active === "Phê duyệt") return "overview";
  if (role === "owner" && ["Cơ sở & sân", "Phân quyền Sport Center"].includes(active)) return "Cơ sở, sân và nhân sự";
  if (role === "manager" && ["Bán hàng", "Xử lý đơn hàng"].includes(active)) return "overview";
  if (role === "player" && active === "Thanh toán") return "Vé của tôi";
  return active;
}

export default function HomePage({
  role = "guest",
  user,
  onLogout,
  onLogin,
  preview = false,
}) {
  const config = roleHomeConfig[role] || roleHomeConfig.guest;
  const hasAssignedCenter = ["manager", "staff", "referee"].includes(role);
  const params = new URLSearchParams(window.location.search);
  const bookingWorkspace = role === "player" || role === "guest";
  const lateEntryRoute = bookingWorkspace && params.get("view") === "late-entry";
  const lateSessionId = Number(params.get("lateSessionId"));
  const [active, setActive] = useState(() =>
    lateEntryRoute ? "Vé giờ lẻ" :
    bookingWorkspace && params.get("view") === "court-booking" ? "Đặt sân" :
    bookingWorkspace && ["booking", "social"].includes(params.get("view")) ? "Xé vé" :
    ["owner", "manager", "staff"].includes(role) && new URLSearchParams(window.location.search).get("view") === "revenue" ? (role === "owner" ? "Kinh doanh" : restoreWorkspace(role, "Thống kê doanh số")) :
    role === 'player' && new URLSearchParams(window.location.search).get('view') === 'invitations' ? 'Lời mời buổi chơi' :
    role !== "guest" && ["messages", "notifications"].includes(new URLSearchParams(window.location.search).get("view")) ? "Thông báo" :
    role === "staff" &&
    (new URLSearchParams(window.location.search).get("view") === "goods-orders" ||
      new URLSearchParams(window.location.search).has("goodsOrderId")) ? "Xử lý đơn hàng" :
    role === "player" &&
    (new URLSearchParams(window.location.search).get("view") === "goods" ||
      new URLSearchParams(window.location.search).has("goodsOrderId")) ? "Cửa hàng" :
    role === "player" &&
    (new URLSearchParams(window.location.search).has("orderId") || new URLSearchParams(window.location.search).get("view") === "tickets")
      ? "Vé của tôi"
      : window.history.state?.tkscHome?.role === role ? restoreWorkspace(role, window.history.state.tkscHome.active) : "overview",
  );
  const [sessionId, setSessionId] = useState(() => lateEntryRoute ? (Number.isSafeInteger(lateSessionId) && lateSessionId > 0 ? lateSessionId : null) : window.history.state?.tkscHome?.role === role ? window.history.state.tkscHome.sessionId : null);
  const [browseSport, setBrowseSport] = useState(() => window.history.state?.tkscHome?.role === role ? window.history.state.tkscHome.browseSport : "ALL");
  const [initialSurveySportId, setInitialSurveySportId] = useState(() =>
    role === "player" && window.history.state?.tkscHome?.role === role
      ? window.history.state.tkscHome.initialSurveySportId ?? null
      : null,
  );
  const assessmentDirty = useRef(false);
  const workspaceLabel = role === "staff" && ["Thanh toán", "Đổi & hoàn vé"].includes(active) ? "Sự cố" : active;
  const navigation = [
    { id: "overview", label: "Trang chủ" },
    ...config.modules.map((label) => ({ id: label, label })),
    ...(role !== "guest" ? [{ id: "Thông báo", label: "Thông báo" }] : []),
  ];
  useEffect(() => {
    // Keep every visited workspace with its detail and filter context.
    const snapshot = { role, active, sessionId, browseSport, initialSurveySportId };
    window.history.replaceState({ ...window.history.state, tkscHome: snapshot }, "");
    function restore(event) {
      const saved = event.state?.tkscHome;
      if (saved?.role !== role) return;
      setActive(restoreWorkspace(role, saved.active));
      setSessionId(saved.sessionId);
      setBrowseSport(saved.browseSport || "ALL");
      setInitialSurveySportId(saved.initialSurveySportId ?? null);
    }
    window.addEventListener("popstate", restore);
    return () => window.removeEventListener("popstate", restore);
  }, [role, active, sessionId, browseSport, initialSurveySportId]);
  useLayoutEffect(() => {
    if (role === 'manager') window.scrollTo({ top: 0, behavior: 'instant' });
  }, [role, active]);
  function remember(next, nextSession = sessionId, url = window.location.href, surveySportId = null) {
    if (next === active && nextSession === sessionId && surveySportId === initialSurveySportId && String(url) === window.location.href) return;
    window.history.pushState({ tkscHome: { role, active: next, sessionId: nextSession, browseSport, initialSurveySportId: surveySportId } }, "", url);
  }
  function confirmAssessmentExit() {
    return !assessmentDirty.current || window.confirm(
      "Phiếu chấm có thay đổi chưa lưu. Bạn có muốn rời màn và bỏ các thay đổi này không?",
    );
  }

  function open(rawLabel, targetId) {
    const label = rawLabel === "Tin nhắn" ? "Thông báo" : rawLabel;
    if (
      label !== "overview" &&
      label !== "Chi tiết buổi chơi" &&
      label !== "Thông báo" &&
      label !== "Hồ sơ cá nhân" &&
      label !== "Hồ sơ kỹ năng" &&
      !(role === "player" && label === "Lời mời buổi chơi") &&
      !(bookingWorkspace && label === "Vé giờ lẻ") &&
      !config.modules.includes(label)
    )
      return;
    if (label !== active && !confirmAssessmentExit()) return;
    const surveySportId = label === "Hồ sơ kỹ năng" ? targetId ?? null : null;
    if (preview || label === "Thanh toán") remember(label, sessionId, window.location.href, surveySportId);
    setInitialSurveySportId(surveySportId);
    setActive(label);
    const nextSession = label === "Vé giờ lẻ" ? targetId ?? null : sessionId;
    if (label === "Vé giờ lẻ") setSessionId(nextSession);
    if (!preview && label !== "Thanh toán") {
      const url = new URL(window.location.href);
      ["orderId", "ticketId", "goodsOrderId", "code", "id", "cancel", "status", "view", "lateSessionId"].forEach((key) =>
        url.searchParams.delete(key),
      );
      if (label === "Xé vé") url.searchParams.set("view", "social");
      if (label === "Đặt sân") url.searchParams.set("view", "court-booking");
      if (label === "Vé giờ lẻ") {
        url.searchParams.set("view", "late-entry");
        if (nextSession) url.searchParams.set("lateSessionId", nextSession);
      }
      if (label === "Thông báo" || label === "Tin nhắn") url.searchParams.set("view", "messages");
      if (label === 'Lời mời buổi chơi') url.searchParams.set('view', 'invitations');
      if (label === 'Vé của tôi') url.searchParams.set('view', 'tickets');
      if (label === "Xử lý đơn hàng") {
        url.searchParams.set("view", "goods-orders");
        if (targetId) url.searchParams.set("goodsOrderId", targetId);
      }
      if (["Kinh doanh", "Thống kê doanh số"].includes(label)) url.searchParams.set("view", "revenue");
      remember(label, nextSession, url, surveySportId);
    }
    window.scrollTo({ top: 0, behavior: "instant" });
  }
  function payment(id) {
    const url = new URL(window.location.href);
    if (id) url.searchParams.set("orderId", id);
    url.searchParams.delete('view');
    url.searchParams.delete('lateSessionId');
    url.searchParams.set("view", "tickets");
    remember("Vé của tôi", sessionId, url);
    setInitialSurveySportId(null);
    setActive("Vé của tôi");
    window.scrollTo({ top: 0, behavior: "instant" });
  }
  function selectSession(id) {
    const url = new URL(window.location.href);
    url.searchParams.delete("view");
    url.searchParams.delete("lateSessionId");
    remember("Chi tiết buổi chơi", id, url);
    setInitialSurveySportId(null);
    setSessionId(id);
    setActive("Chi tiết buổi chơi");
    window.scrollTo({ top: 0, behavior: "instant" });
  }
  useEffect(() => {
    const onOpenSessionEvent = (e) => {
      const targetId = e.detail?.sessionId;
      if (targetId) {
        selectSession(targetId);
      }
    };
    window.addEventListener("tksc:open-session", onOpenSessionEvent);
    const onInvitations = () => open('Lời mời buổi chơi');
    window.addEventListener('tksc:open-invitations', onInvitations);
    return () => { window.removeEventListener("tksc:open-session", onOpenSessionEvent); window.removeEventListener('tksc:open-invitations', onInvitations); };
  }, []);
  if (role === "guest") {
    const browse = (sport = "ALL") => {
      setBrowseSport(sport);
      open("Xé vé");
    };
    const login =
      onLogin ||
      (() => window.location.assign("/player/login" + window.location.search));
    return (
      <GuestLayout
        isOverview={active === "overview"}
        onHome={() => open("overview")}
        onBrowse={browse}
        onCourtBooking={() => open("Đặt sân")}
        bookingPage={["Chi tiết buổi chơi", "Vé giờ lẻ"].includes(active) ? "Xé vé" : active}
        onLogin={login}
      >
        {active === "overview" ? (
          <GuestHome
            onBrowse={browse}
            onSelectSession={selectSession}
            onMoreOngoing={() => open("Vé giờ lẻ")}
            onSelectOngoing={id => open("Vé giờ lẻ", id)}
            onLogin={login}
            preview={preview}
          />
        ) : (
          <HomeWorkspace
            role={role}
            active={active}
            user={user}
            preview={false}
            sessionId={sessionId}
            onOpen={open}
            onLogin={login}
            onPayment={payment}
            onSelectSession={selectSession}
            initialSport={browseSport}
            onBrowseSport={browse}
          />
        )}
        <PlayerChatbot guest preview={preview} />
      </GuestLayout>
    );
  }
  if (role === "player") {
    const browse = (sport = "ALL") => {
      setBrowseSport(sport);
      open("Xé vé");
    };
    return (
      <PlayerLayout
        navigation={navigation}
        activeId={["Chi tiết buổi chơi", "Vé giờ lẻ"].includes(active) ? "Xé vé" : active === "Lời mời buổi chơi" ? "Thông báo" : active === "Thanh toán" ? "Vé của tôi" : active}
        onNavigate={open}
        onLogout={onLogout}
        accountName={user?.fullName}
      >
        {active === "overview" ? (
          <PlayerHome
            preview={preview}
            onBrowse={() => browse("ALL")}
            onTickets={() => open("Vé của tôi")}
            onMoreOngoing={() => open("Vé giờ lẻ")}
            onSelectOngoing={id => open("Vé giờ lẻ", id)}
            onSelectSession={selectSession}
          />
        ) : (
          <div className="player-container player-workspace">
            <HomeWorkspace
              role={role}
              active={active}
              user={user}
              preview={preview}
              sessionId={sessionId}
              onOpen={open}
              onLogin={onLogin}
              onPayment={payment}
              onSelectSession={selectSession}
              initialSport={browseSport}
              initialSurveySportId={initialSurveySportId}
              onBrowseSport={browse}
            />
          </div>
        )}
        <PlayerChatbot preview={preview} />
      </PlayerLayout>
    );
  }
  return (
    <HomeLayout
      role={role}
      roleLabel={config.label}
      accountName={user?.fullName}
      onLogout={onLogout && (() => { if (confirmAssessmentExit()) onLogout(); })}
      onLogin={onLogin}
      onHome={() => open("overview")}
      navigation={navigation}
      activeId={active === "Chi tiết buổi chơi" ? "Xé vé" : active === "Lời mời buổi chơi" ? "Thông báo" : workspaceLabel}
      onNavigate={open}
      hero={
        active === "overview"
          ? {
              ...config,
              action: (
                <button
                  className="button button-primary"
                  onClick={() => open(config.modules[0])}
                >
                  {config.action}
                  <span aria-hidden="true">↗</span>
                </button>
              ),
            }
          : null
      }
    >
      {!preview && (role === "owner" || (hasAssignedCenter && active === "overview")) && <SportCenterBadge compact={role === 'manager'} />}
      {active === "overview" ? (
        <>{!preview && !["referee", "staff", "owner"].includes(role) && <OperationsOverview role={role} />}<HomeOverview config={config} preview={preview} onOpen={open} role={role} /></>
      ) : (
        <div className="home-workspace">
          <div className="home-breadcrumb">
            <button onClick={() => open("overview")}>Trang chủ</button>
            <span>/</span>
            <span>{workspaceLabel}</span>
            {!preview && hasAssignedCenter && <SportCenterBadge inline />}
            {!preview && role === "system-admin" && <span className="home-breadcrumb-center">Toàn hệ thống</span>}
          </div>
          <HomeWorkspace
            role={role}
            active={active}
            user={user}
            preview={preview}
            sessionId={sessionId}
            onOpen={open}
            onLogin={onLogin}
            onPayment={payment}
            onSelectSession={selectSession}
            assessmentDirty={assessmentDirty}
          />
        </div>
      )}
    </HomeLayout>
  );
}
