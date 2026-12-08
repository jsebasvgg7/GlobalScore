export const sections = Object.freeze({
  dashboard: 'dashboard',
  ranking: 'community-ranking',
  history: 'historical-vault',
  stats: 'personal-statistics',
  world: 'world-cup',
  notes: 'personal-notes',
  logbook: 'match-logbook',
  rooms: 'private-rooms',
  albums: 'album-collection',
  profile: 'account-profile',
  notifications: 'notification-center',
  plus: 'plus-membership',
  admin: 'management-overview',
});

export function sectionPath(section, parameters = {}) {
  const search = new URLSearchParams({ section, ...parameters });
  return `/app?${search}`;
}

export const paths = Object.freeze(Object.fromEntries(
  Object.entries(sections).map(([name, section]) => [name, sectionPath(section)])
));

export function roomPath(roomId) {
  return sectionPath(sections.rooms, { room: roomId });
}

export function selectedSection(search) {
  return new URLSearchParams(search).get('section') ?? sections.dashboard;
}

export function isSectionActive(location, target) {
  return location.pathname.replace(/\/$/, '') === '/app'
    && selectedSection(location.search) === selectedSection(new URL(target, 'https://globalscore.me').search);
}

export const legacySections = Object.freeze({
  '/ranking': sections.ranking,
  '/history': sections.history,
  '/stats': sections.stats,
  '/world': sections.world,
  '/notes': sections.notes,
  '/libreta': sections.logbook,
  '/libreta/salas': sections.rooms,
  '/albums': sections.albums,
  '/profile': sections.profile,
  '/notifications': sections.notifications,
  '/plus': sections.plus,
  '/admin': sections.admin,
});

export function migrateLegacyLocation(location, roomId) {
  const section = roomId ? sections.rooms : legacySections[location.pathname.replace(/\/$/, '')];
  if (!section) return null;
  const search = new URLSearchParams(location.search);
  search.set('section', section);
  if (roomId) search.set('room', roomId);
  return { pathname: '/app', search: `?${search}`, hash: location.hash };
}
