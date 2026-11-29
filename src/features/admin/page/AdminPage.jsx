import React, { useState } from 'react';
import { AlertCircle } from 'lucide-react';

// Hooks
import {
  useAdminData,
  useAdminMatches,
  useAdminLeagues,
  useAdminAwards,
  useAdminAchievements,
  useAdminCrowns,
  useAdminTrophies,
  useAdminBanners,
  useAdminBots
} from '@/features/admin';

// Utils
import { getFilteredItems, calculateStats, getMatchLeagueOptions } from '@/shared/utils/adminFilters';

// Componentes
import {
  MobileAdmin,
  MobileAdminFAB,
  useIsMobile
} from '@/features/admin';

import {
  AdminStatsOverview,
  AdminNavigationTabs,
  AdminControls,
  AdminMatchFilters,
  AdminMatchesList,
  AdminLeaguesList,
  AdminAwardsList,
  AdminAchievementsList,
  AdminTitlesList,
  AdminCrownsSection,
  AdminTrophiesSection,
  AdminBannersList,
  AdminRightPanel,
  AdminHistorical,
  AdminBotsSection,

} from '@/features/admin';

import {
  ToastContainer,
  useToast
} from '@/shared/ui/Toast';

import AdminPlusSection from '../components/AdminPlusSection';
import AdminPushSection from '../components/AdminPushSection';
import '../styles/AdminRightPanel.css';
import '../styles/AdminBanners.css';
import '../styles/AdminHistorical.css';
import '../styles/MobileAdmin.css';
import '../styles/AdminModal.css';
import './AdminPage.css';

export default function AdminPage({ currentUser }) {
  // ── UI state ──────────────────────────────────────────────────
  const [activeSection, setActiveSection] = useState('matches');
  const [searchTerm, setSearchTerm] = useState('');
  const [filterStatus, setFilterStatus] = useState('all');
  const [filterLeague, setFilterLeague] = useState('all');
  const [sortBy, setSortBy] = useState('recent');

  // ── Panel derecho ─────────────────────────────────────────────
  const [panelMode, setPanelMode] = useState('add');
  const [panelItem, setPanelItem] = useState(null);

  const resetPanel = () => { setPanelMode('add'); setPanelItem(null); };
  const isMobile = useIsMobile();
  const [mobileSheetOpen, setMobileSheetOpen] = useState(false);

  const toast = useToast();

  // ── Data ──────────────────────────────────────────────────────
  const {
    matches, leagues, awards, achievements, titles,
    users, crownHistory, banners,
    globalUsers, trophyHistory,
    bots,
    loading, loadData,
  } = useAdminData();

  // ── Hooks de acciones ─────────────────────────────────────────
  const { handleAddMatch, handleFinishMatch, handleDeleteMatch }
    = useAdminMatches(loadData, toast);

  const { handleAddLeague, handleFinishLeague, handleDeleteLeague }
    = useAdminLeagues(loadData, toast);

  const { handleAddAward, handleFinishAward, handleDeleteAward }
    = useAdminAwards(loadData, toast);

  const { handleSaveAchievement, handleDeleteAchievement, handleSaveTitle, handleDeleteTitle }
    = useAdminAchievements(loadData, toast);

  const { handleAwardCrown, handleResetMonthlyStats }
    = useAdminCrowns(loadData, toast);

  const { handleAwardTrophy, handleResetGlobalStats }
    = useAdminTrophies(loadData, toast);

  const { handleCreateBanner, handleDeleteBanner, handleAssignBanner, handleRevokeBanner }
    = useAdminBanners(loadData, toast);

  const { handleSaveBot }
    = useAdminBots(loadData, toast);

  // ── Cambiar tab → resetear panel ─────────────────────────────
  const handleSetSection = (section) => {
    setActiveSection(section);
    resetPanel();
  };

  // ── Handlers panel ────────────────────────────────────────────
  const handleFinishClick = (item) => {
    setPanelItem(item);
    setPanelMode('finish');
    if (isMobile) setMobileSheetOpen(true);
  };

  const handleEditClick = (item) => {
    setPanelItem(item);
    setPanelMode('edit');
    if (isMobile) setMobileSheetOpen(true);
  };

  const handleAssignClick = () => {
    setPanelMode('assign');
    setPanelItem(null);
  };

  // ── Wrappers con reset ────────────────────────────────────────
  const handleFinishMatchPanel = async (id, home, away, advancing) => {
    await handleFinishMatch(id, home, away, advancing);
    resetPanel();
  };

  const handleFinishLeaguePanel = async (id, data) => {
    await handleFinishLeague(id, data);
    resetPanel();
  };

  const handleFinishAwardPanel = async (id, winner) => {
    await handleFinishAward(id, winner);
    resetPanel();
  };

  const handlePanelAdd = async (data) => {
    switch (activeSection) {
      case 'matches': await handleAddMatch(data); break;
      case 'leagues': await handleAddLeague(data); break;
      case 'awards': await handleAddAward(data); break;
      case 'achievements': await handleSaveAchievement(data); break;
      case 'titles': await handleSaveTitle(data); break;
      case 'crowns': await handleAwardCrown(
        data.winnerId, data.monthLabel, currentUser?.id); break;
      case 'trophies': await handleAwardTrophy(
        data.winnerId, data.editionLabel, currentUser?.id); break;
      case 'banners': await handleCreateBanner(
        { name: data.name, description: data.description }, data.file); break;
      default: break;
    }
    loadData();
  };

  const handlePanelFinish = async (...args) => {
    switch (activeSection) {
      case 'matches': await handleFinishMatchPanel(...args); break;
      case 'leagues': await handleFinishLeaguePanel(...args); break;
      case 'awards': await handleFinishAwardPanel(...args); break;
      default: break;
    }
  };

  const handlePanelSave = async (data) => {
    switch (activeSection) {
      case 'achievements': await handleSaveAchievement(data); break;
      case 'titles': await handleSaveTitle(data); break;
      case 'bots': await handleSaveBot(data); break;
      default: break;
    }
    loadData();
    resetPanel();
  };

  const handlePanelDelete = async (id) => {
    switch (activeSection) {
      case 'achievements': await handleDeleteAchievement(id); break;
      case 'titles': await handleDeleteTitle(id); break;
      default: break;
    }
    loadData();
    resetPanel();
  };

  // ── Filtered items ────────────────────────────────────────────
  const matchLeagueOptions = getMatchLeagueOptions(matches);
  const activeLeague = matchLeagueOptions.some(o => o.value === filterLeague) ? filterLeague : 'all';

  const filteredItems = getFilteredItems(
    activeSection, searchTerm, filterStatus,
    { matches, leagues, awards, achievements, titles, users, crownHistory, banners, globalUsers, trophyHistory, bots },
    { league: activeLeague, sortBy }
  );

  const hasActiveMatchFilters =
    filterStatus !== 'all' || activeLeague !== 'all' || sortBy !== 'recent' || searchTerm.trim() !== '';

  const clearMatchFilters = () => {
    setSearchTerm('');
    setFilterStatus('all');
    setFilterLeague('all');
    setSortBy('recent');
  };

  const stats = calculateStats({ matches, leagues, awards, achievements, titles, crownHistory, banners, trophyHistory, bots });

  // ── La sección histórica tiene su propio layout completo ──────
  // No necesita el panel derecho ni los controles normales
  const isHistorical = activeSection === 'historical';
  const isPush = activeSection === 'push' || activeSection === 'plus';
  const hasStandaloneSection = isHistorical || isPush;

  const navigationTabs = (
    <AdminNavigationTabs activeSection={activeSection} setActiveSection={handleSetSection} stats={stats} />
  );

  if (loading) {
    return (
      <div className="admin-page-loading">
        <div className="spinner-large" />
        <p>Cargando panel...</p>
      </div>
    );
  }

  return (
    <>
      <div className="admin-page page-root">

        {/* ── Tabs de navegación — siempre visibles ── */}
        {/* Pasamos la sección histórica a AdminNavigationTabs */}
        {isPush ? (
          <div className="admin-shell-row admin-push-layout">
            <>{activeSection === 'plus' ? <AdminPlusSection navigation={navigationTabs} /> : <AdminPushSection>
              <AdminStatsOverview stats={stats} />
              {navigationTabs}
            </AdminPushSection>}</>
          </div>
        ) : (
          <div className={isHistorical ? 'admin-shell-historical' : 'admin-shell-row'}>
            {/* ── Columna izquierda (solo en secciones normales) ── */}
            <div className={isHistorical ? 'admin-hist-left' : 'admin-left-col'}>

              {/* Stats: ocultar en histórico para no confundir */}
              {!isHistorical && <AdminStatsOverview stats={stats} />}

              {navigationTabs}

              {/* Controles de búsqueda/filtro: solo en secciones normales */}
              {!isHistorical && (
                <AdminControls
                  activeSection={activeSection}
                  searchTerm={searchTerm}
                  setSearchTerm={setSearchTerm}
                  filterStatus={filterStatus}
                  setFilterStatus={setFilterStatus}
                  onAddNew={isMobile ? () => { resetPanel(); setMobileSheetOpen(true); } : resetPanel}
                />
              )}

              {!isHistorical && activeSection === 'matches' && (
                <AdminMatchFilters
                  total={Array.isArray(matches) ? matches.length : 0}
                  leagues={matchLeagueOptions}
                  league={activeLeague}
                  setLeague={setFilterLeague}
                  sortBy={sortBy}
                  setSortBy={setSortBy}
                  hasActiveFilters={hasActiveMatchFilters}
                  onClear={clearMatchFilters}
                />
              )}

              {/* ── Contenido principal ── */}
              {isHistorical ? (
                <AdminHistorical />
              ) : (
                <div className="admin-content-area">
                  {activeSection === 'matches' && (
                    <AdminMatchesList
                      matches={Array.isArray(filteredItems) ? filteredItems : []}
                      onFinish={handleFinishClick}
                      onDelete={handleDeleteMatch}
                    />
                  )}
                  {activeSection === 'leagues' && (
                    <AdminLeaguesList
                      leagues={Array.isArray(filteredItems) ? filteredItems : []}
                      onFinish={handleFinishClick}
                      onDelete={handleDeleteLeague}
                    />
                  )}
                  {activeSection === 'awards' && (
                    <AdminAwardsList
                      awards={Array.isArray(filteredItems) ? filteredItems : []}
                      onFinish={handleFinishClick}
                      onDelete={handleDeleteAward}
                    />
                  )}
                  {activeSection === 'achievements' && (
                    <AdminAchievementsList
                      achievements={Array.isArray(filteredItems) ? filteredItems : []}
                      onEdit={handleEditClick}
                      onDelete={handleDeleteAchievement}
                    />
                  )}
                  {activeSection === 'titles' && (
                    <AdminTitlesList
                      titles={Array.isArray(filteredItems) ? filteredItems : []}
                      onEdit={handleEditClick}
                      onDelete={handleDeleteTitle}
                    />
                  )}
                  {activeSection === 'crowns' && (
                    <AdminCrownsSection
                      top10={filteredItems.top10}
                      history={filteredItems.history}
                      onResetStats={handleResetMonthlyStats}
                    />
                  )}
                  {activeSection === 'trophies' && (
                    <AdminTrophiesSection
                      top10={filteredItems.top10}
                      history={filteredItems.history}
                      onResetStats={handleResetGlobalStats}
                    />
                  )}
                  {activeSection === 'banners' && (
                    <AdminBannersList
                      banners={Array.isArray(filteredItems) ? filteredItems : banners}
                      onDelete={handleDeleteBanner}
                      onAssign={handleAssignClick}
                    />
                  )}
                  {activeSection === 'bots' && (
                    <AdminBotsSection
                      bots={Array.isArray(filteredItems) ? filteredItems : []}
                      onEdit={handleEditClick}
                    />
                  )}

                  {Array.isArray(filteredItems) && filteredItems.length === 0 &&
                    activeSection !== 'crowns' && activeSection !== 'trophies' && activeSection !== 'bots' && (
                      <div className="admin-empty-state">
                        <AlertCircle size={40} />
                        <p>No hay {activeSection} para mostrar</p>
                      </div>
                    )}
                </div>
              )}
            </div>

            {/* ── Panel derecho: solo en secciones normales ── */}
            {!isHistorical && (
              <AdminRightPanel
                activeSection={activeSection}
                panelMode={panelMode}
                panelItem={panelItem}
                onAdd={handlePanelAdd}
                onFinish={handlePanelFinish}
                onSave={handlePanelSave}
                onDelete={handlePanelDelete}
                onResetPanel={resetPanel}
                users={activeSection === 'trophies' ? globalUsers : users}
                banners={banners}
                onAssignBanner={handleAssignBanner}
                onRevokeBanner={handleRevokeBanner}
              />
            )}
          </div>
        )}

        {/* ── FAB + BottomSheet mobile (solo en secciones normales) ── */}
        {isMobile && !hasStandaloneSection && (
          <>
            <MobileAdminFAB
              activeSection={activeSection}
              onOpen={() => { resetPanel(); setMobileSheetOpen(true); }}
            />
            <MobileAdmin
              isOpen={mobileSheetOpen}
              onClose={() => setMobileSheetOpen(false)}
              activeSection={activeSection}
              panelMode={panelMode}
              panelItem={panelItem}
              onAdd={handlePanelAdd}
              onFinish={handlePanelFinish}
              onSave={handlePanelSave}
              onDelete={handlePanelDelete}
              users={activeSection === 'trophies' ? globalUsers : users}
              banners={banners}
              onAssignBanner={handleAssignBanner}
              onRevokeBanner={handleRevokeBanner}
            />
          </>
        )}
      </div>

      <ToastContainer toasts={toast.toasts} removeToast={toast.removeToast} />
    </>
  );
}