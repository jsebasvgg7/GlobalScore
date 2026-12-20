import { useProbabilitySession } from '@/shared/hooks/useProbabilityPreference';
import { BrowserRouter, Routes, Route, Navigate, useLocation, useParams } from "react-router-dom";
import { lazy, Suspense, useEffect, useMemo, useState } from "react";
import { supabase } from '@/shared/services/supabase/client';
import { ThemeProvider } from './context/ThemeContext';
import { resetWelcome } from "@/features/auth/page/LoginPage";

import { Header } from "@/shared/layout";
import LoginPage from "@/features/auth/page/LoginPage";
import TermsGate, { termsVersion } from "@/features/auth/components/TermsGate";
import RegisterPage from "@/features/auth/page/RegisterPage";
import ForgotPasswordPage from "@/features/auth/page/ForgotPasswordPage";
import ResetPasswordPage from "@/features/auth/page/ResetPasswordPage";
import DashboardPage from "@/features/dashboard/page/DashboardPage";
import RankingPage from "@/features/ranking/page/RankingPage";
import HistoryPage from "@/features/history/page/HistoryPage";
import RequireAdmin from '@/features/auth/components/RequireAdmin';
import { useAdminAccess } from '@/features/auth/useAdminAccess';
import NotFoundPage from '@/shared/pages/NotFoundPage';
import { paths, sections, legacySections, migrateLegacyLocation, selectedSection } from '@/shared/routing/paths';

import ProfileSettingsPage from "@/features/profile/page/ProfileSettingsPage";
import NotificationsPage from "@/features/notifications/page/NotificationsPage";
import StatsPage from "@/features/stats/page/StatsPage";
import WorldCupPage from "@/features/worldcup/page/WorldCupPage";
import AlbumsPage from "@/features/albums/page/AlbumsPage";
import NotesPage from "@/features/notes/page/NotesPage";
import LogbookPage from "@/features/logbook/page/LogbookPage";
import RoomsPage from "@/features/logbook/page/RoomsPage";
import RoomPage from "@/features/logbook/page/RoomPage";
import { PageLoader } from "@/shared/ui";
import "./styles/layout.css";
import PlusPage from './features/plus/PlusPage';
import LegalPage from './features/legal/LegalPage';
import Footer from './shared/layout/Footer';
import SearchMetadata from './shared/routing/SearchMetadata';

const AdminPage = lazy(() => import('@/features/admin/page/AdminPage'));
const PlusActivationPreview = import.meta.env.DEV
  ? lazy(() => import('@/features/plus/preview/PlusActivationPreview'))
  : null;

export default function App() {
  return (
    <BrowserRouter>
      <SearchMetadata />
      <Routes>
        {import.meta.env.DEV && <Route path="/preview/plus-activation" element={
          <Suspense fallback={<PageLoader />}><PlusActivationPreview /></Suspense>
        } />}
        <Route path="*" element={<AppContent />} />
      </Routes>
    </BrowserRouter>
  );
}

function AppContent() {
  const location = useLocation();
  const { pathname } = location;
  const isLegalRoute = pathname.startsWith('/legal/');
  const [session, setSession] = useState(null);
  const [currentUser, setCurrentUser] = useState(null);
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [initialLoad, setInitialLoad] = useState(true);
  const [showProfile, setShowProfile] = useState(false);
  useProbabilitySession(currentUser, session?.user?.id);
  const adminAccess = useAdminAccess(session?.user?.id, location.key);
  const visibleUser = useMemo(() => currentUser && currentUser.auth_id === session?.user?.id
    ? { ...currentUser, is_admin: adminAccess.allowed }
    : null, [currentUser, session?.user?.id, adminAccess.allowed]);

  useEffect(() => {
    if (loading && initialLoad && !isLegalRoute) {
      document.body.classList.add('loading');
    } else {
      document.body.classList.remove('loading');
    }

    return () => {
      document.body.classList.remove('loading');
    };
  }, [loading, initialLoad, isLegalRoute]);

  useEffect(() => {
    let mounted = true;

    supabase.auth.getSession().then(({ data }) => {
      if (!mounted) return;

      setSession(data?.session || null);

      if (data?.session) {
        loadUserData(data.session.user.id);
      } else {
        setLoading(false);
        setInitialLoad(false);
      }
    });

    const { data: listener } = supabase.auth.onAuthStateChange(
      (_event, session) => {
        if (!mounted) return;

        // Resetear el welcome screen cuando el usuario cierra sesión,
        // ANTES de que React monte LoginPage de nuevo.
        if (_event === "SIGNED_OUT") {
          resetWelcome();
        }

        setSession(session);
        if (session) {
          loadUserData(session.user.id);
        } else {
          setLoading(false);
          setCurrentUser(null);
        }
      }
    );

    return () => {
      mounted = false;
      listener.subscription.unsubscribe();
    };
  }, []);

  const loadUserData = async (authId) => {
    try {
      console.log("🔍 Loading user data for auth_id:", authId);

      const { data: profile, error: profileError } = await supabase
        .from("users")
        .select("*")
        .eq("auth_id", authId)
        .maybeSingle();

      if (profileError) {
        console.error("❌ Profile error:", profileError);

        if (profileError.message.includes('permission')) {
          console.log("🚪 Signing out due to permission error");
          await supabase.auth.signOut();
          setSession(null);
          setCurrentUser(null);
          setLoading(false);
          setInitialLoad(false);
          return;
        }
      }

      if (!profile) {
        console.log("📝 Perfil no encontrado, creando uno nuevo...");

        const { data: { user: authUser } } = await supabase.auth.getUser();

        if (!authUser) {
          console.error("❌ No se pudo obtener usuario de Auth");
          await supabase.auth.signOut();
          setSession(null);
          setCurrentUser(null);
          setLoading(false);
          setInitialLoad(false);
          return;
        }

        const userName = authUser.user_metadata?.name ||
          authUser.user_metadata?.display_name ||
          authUser.email?.split('@')[0] ||
          "Usuario";

        const { data: newProfile, error: createError } = await supabase
          .from("users")
          .insert({
            auth_id: authUser.id,
            name: userName,
            email: authUser.email,
            points: 0,
            predictions: 0,
            correct: 0,
            monthly_points: 0,
            monthly_predictions: 0,
            monthly_correct: 0,
            current_streak: 0,
            best_streak: 0,
            level: 1,
            monthly_championships: 0
          })
          .select()
          .single();

        if (createError) {
          console.error("❌ Error al crear perfil:", createError);

          if (createError.code === '23505') {
            const { data: existingProfile } = await supabase
              .from("users")
              .select("*")
              .eq("auth_id", authId)
              .single();

            if (existingProfile) {
              console.log("✅ Perfil duplicado encontrado:", existingProfile);
              setCurrentUser(existingProfile);
            } else {
              await supabase.auth.signOut();
              setSession(null);
              setCurrentUser(null);
              setLoading(false);
              setInitialLoad(false);
              return;
            }
          } else {
            await supabase.auth.signOut();
            setSession(null);
            setCurrentUser(null);
            setLoading(false);
            setInitialLoad(false);
            return;
          }
        } else {
          console.log("✅ Perfil creado exitosamente:", newProfile);
          setCurrentUser(newProfile);
        }
      } else {
        console.log("✅ Profile loaded:", profile);
        setCurrentUser(profile);
      }

      const { data: userList, error: usersError } = await supabase
        .from("users")
        .select("*")
        .order("points", { ascending: false });

      if (usersError) {
        console.error("⚠️ Error loading users list:", usersError);
      } else {
        setUsers(userList || []);
      }

    } catch (err) {
      console.error("💥 Unexpected error loading user data:", err);
      console.error("Error manteniendo sesión activa");
    } finally {
      setTimeout(() => {
        setLoading(false);
        setInitialLoad(false);
      }, 300);
    }
  };

  if (loading && initialLoad && !isLegalRoute) {
    return <PageLoader />;
  }

  if (session && session.user.user_metadata?.terms_version !== termsVersion && !isLegalRoute) {
    return (
      <ThemeProvider>
          <Routes>
            <Route path="/legal/:document" element={<LegalPage />} />
            <Route path="/reset-password" element={<ResetPasswordPage />} />
            <Route path="*" element={<TermsGate key={session.user.id} />} />
          </Routes>
      </ThemeProvider>
    );
  }

  return (
    <ThemeProvider>
        {session && currentUser && !isLegalRoute && (
          <Header
            currentUser={visibleUser}
            users={users}
            onProfileClick={() => setShowProfile(!showProfile)}
          />
        )}

        <Routes>
          <Route path="/legal/:document" element={<LegalPage />} />
          {/* ── Rutas públicas ── */}
          <Route
            path="/"
            element={session ? <Navigate to={authenticatedDestination(location)} replace /> : <LoginPage />}
          />
          <Route
            path="/register"
            element={session ? <Navigate to={authenticatedDestination(location)} replace /> : <RegisterPage />}
          />
          <Route
            path="/forgot-password"
            element={session ? <Navigate to={authenticatedDestination(location)} replace /> : <ForgotPasswordPage />}
          />
          <Route
            path="/reset-password"
            element={<ResetPasswordPage />}
          />

          <Route path="/app" element={session
            ? <WorkspaceSection key={session.user.id} currentUser={visibleUser} users={users} adminAccess={adminAccess} />
            : <Navigate to="/" replace state={{ returnTo: location.pathname + location.search + location.hash }} />} />
          {Object.keys(legacySections).map(path => (
            <Route key={path} path={path} element={<LegacyRedirect />} />
          ))}
          <Route path="/libreta/salas/:roomId" element={<LegacyRedirect />} />
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
        {(isLegalRoute || !session) && <Footer />}
    </ThemeProvider>
  );
}

function authenticatedDestination(location) {
  const target = location.state?.returnTo;
  return typeof target === 'string' && /^\/app(?:[?#]|$)/.test(target) ? target : paths.dashboard;
}

function LegacyRedirect() {
  const location = useLocation();
  const { roomId } = useParams();
  const target = migrateLegacyLocation(location, roomId);
  return target ? <Navigate to={target} state={location.state} replace /> : <NotFoundPage />;
}

function WorkspaceSection({ currentUser, users, adminAccess }) {
  const location = useLocation();
  const section = selectedSection(location.search);
  const roomId = new URLSearchParams(location.search).get('room');
  if (!new URLSearchParams(location.search).has('section')) {
    const search = new URLSearchParams(location.search);
    search.set('section', sections.dashboard);
    return <Navigate to={{ pathname: '/app', search: `?${search}`, hash: location.hash }} state={location.state} replace />;
  }
  if (section === sections.admin && adminAccess.allowed && !currentUser) return <PageLoader />;
  if (section === sections.admin) return (
    <RequireAdmin access={adminAccess}>
      <Suspense fallback={<PageLoader />}><AdminPage key={currentUser?.auth_id} currentUser={currentUser} users={users} /></Suspense>
    </RequireAdmin>
  );
  if (!Object.values(sections).includes(section)) return <NotFoundPage />;
  if (!currentUser) return <PageLoader />;
  switch (section) {
    case sections.dashboard: return <DashboardPage />;
    case sections.ranking: return <RankingPage currentUser={currentUser} users={users} />;
    case sections.history: return <HistoryPage />;
    case sections.stats: return <StatsPage currentUser={currentUser} />;
    case sections.world: return <WorldCupPage currentUser={currentUser} />;
    case sections.notes: return <NotesPage currentUser={currentUser} />;
    case sections.logbook: return <LogbookPage currentUser={currentUser} />;
    case sections.rooms: return roomId
      ? <RoomPage key={roomId} roomId={roomId} currentUser={currentUser} />
      : <RoomsPage currentUser={currentUser} />;
    case sections.albums: return <AlbumsPage currentUser={currentUser} />;
    case sections.profile: return <ProfileSettingsPage currentUser={currentUser} onBack={() => window.history.back()} />;
    case sections.notifications: return <NotificationsPage currentUser={currentUser} />;
    case sections.plus: return <PlusPage key={currentUser.auth_id} />;
    default: return <NotFoundPage />;
  }
}
