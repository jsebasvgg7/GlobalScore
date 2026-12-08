// ============================================
// LOGO HELPER - Equipos, Ligas y Premios
// ============================================

const TEAM_LOGOS_BUCKET = 'team-logos';
const LEAGUE_LOGOS_BUCKET = 'league-logos';
const AWARD_LOGOS_BUCKET = 'award-logos';
const LEAGUE_LOGOS_BASE_URL = `https://auquyjigjceqzwpjbbff.supabase.co/storage/v1/object/public/${LEAGUE_LOGOS_BUCKET}`;
const WORLD_CUP_LOGOS_BUCKET = 'world-cup-logos';

// ============================================
// MAPEO DE EQUIPOS (Clubes)
// ============================================
export const teamSlugMap = {
  // 🇬🇧 Inglaterra - Premier League
  'MUN': 'manchesterunited',
  'LIV': 'liverpool',
  'ARS': 'arsenal',
  'CHE': 'chelsea',
  'MCI': 'manchestercity',
  'TOT': 'tottenham',
  'NEW': 'newcastle',
  'AVL': 'astonvilla',
  'WHU': 'westham',
  'BHA': 'brighton',
  'LEE': 'leeds',
  'SUN': 'sunderland',
  'EVE': 'everton',
  'BRE': 'brentford',
  'WOL': 'wolves',
  'FUL': 'fulham',
  'CRY': 'crystalpalace',
  'BOU': 'bournemouth',
  'NFO': 'nottingham_forest',
  'BUR': 'burnley',
  'COV': 'coventry',
  'IPS': 'ipswich_town_',
  'HUL': 'hull_city',

  // 🇪🇸 España - LaLiga
  'RMA': 'realmadrid',
  'FCB': 'barcelona',
  'ATM': 'atlmadrid',
  'SEV': 'sevilla',
  'BET': 'betis',
  'VAL': 'valencia',
  'VIL': 'villarreal',
  'ATH': 'athletic',
  'RSO': 'realsociedad',
  'CEL': 'celta',
  'ESP': 'espanyol',
  'MLL': 'mallorca',
  'RAY': 'rayovallecano',
  'GET': 'getafe',
  'ALA': 'alaves',
  'ELC': 'elche',
  'GIR': 'girona',
  'LEV': 'levante',
  'OVI': 'realoviedo',
  'OSA': 'osasuna',
  'DEP': 'deportivolacoruna',
  'RDS': 'racingsantander',
  'MGA': 'malaga',

  // 🇮🇹 Italia - Serie A
  'INT': 'inter',
  'MIL': 'milan',
  'JUV': 'juventus',
  'NAP': 'napoli',
  'ROM': 'roma',
  'LAZ': 'lazio',
  'ATA': 'atalanta',
  'FIO': 'fiorentina',
  'TOR': 'torino',
  'BOL': 'bologna',
  'SAS': 'sassuolo',
  'UDI': 'udinese',
  'GEN': 'genoa',
  'CAG': 'cagliari',
  'VER': 'hellasverona',
  'LEC': 'lecce',
  'PAR': 'parma',
  'PIS': 'pisa',
  'COM': 'como',
  'CRE': 'cremonese',
  'VEN': 'venezia',
  'FRO': 'frosinone',
  'MNZ': 'monza',

  // 🇩🇪 Alemania - Bundesliga
  'BAY': 'bayernmunchen',
  'BVB': 'borussiadortmund',
  'RBL': 'rbleipzig',
  'B04': 'bayerleverkusen',
  'AUG': 'augsburgo',
  'BMG': 'bmonchengladbach',
  'SGE': 'eintrachtfrankfurt',
  'WOB': 'wolfsburg',
  'VFB': 'stuttgart',
  'HOF': 'hoffenheim',
  'SCF': 'freiburg',
  'FCU': 'unionberlin',
  'HEI': 'heidenheim',
  'STP': 'st_pauli',
  'M05': 'mainz05',
  'HSV': 'hamburgo',
  'SVW': 'werderbremen',
  'KOE': 'koln',
  'S04': 'schalke04',
  'ELV': 'elversberg',
  'PAD': 'paderborn07',

  // 🇫🇷 Francia - Ligue 1
  'PSG': 'psg',
  'OGM': 'olimpiquemarsella',
  'OLY': 'olimpiquelyon',
  'MON': 'monaco',
  'LIL': 'lille',
  'REN': 'rennais',
  'NIC': 'nice',
  'NAN': 'nantes',
  'STR': 'strasbourg',
  'ANG': 'angers',
  'AUX': 'auxerre',
  'TOU': 'toulouse',
  'HAC': 'havre',
  'SBR': 'stadebretois',
  'LOR': 'lorient',
  'MET': 'metz',
  'PFC': 'paris_fc',
  'LEN': 'racinglens',
  'EST': 'troyes',
  'LEM': 'le_mans',

  // 🌍 Otras ligas / competiciones europeas
  'AJA': 'ajax',
  'BEN': 'benfica',
  'SCP': 'sporting',
  'PAF': 'pafos',
  'SLP': 'slavia_praga',
  'KAI': 'kairat_almaty',
  'GAL': 'galatasaray',
  'FCK': 'fc_copenhague',
  'EIN': 'eintrachtfrankfurt',
  'CLB': 'clubbrugge',
  'USG': 'union_saint_gilloise',
  'QAR': 'qarabag',
  'OLI': 'olympiacos',
  'PSV': 'psv',
  'BOD': 'bodo_glimt',

  // 🏆 Europa League (carpeta europa-league) - CODIGOS SUGERIDOS, ajustalos a los de tu BD
  'AND': 'anderlecht',
  'OMO': 'acomonia',
  'ARA': 'ararat',
  'AZA': 'azalkmaar',
  'BES': 'besiktas',
  'CLT': 'celtic',
  'DZG': 'dinamozagreb',
  'FTC': 'ferencvaros',
  'HBS': 'hapoelbeersheva',
  'JAG': 'jagiellonia',
  'LPO': 'lechpoznan',
  'LSO': 'levskisofia',
  'LSK': 'lillestrom',
  'NEC': 'necnijmegen',
  'NKC': 'nkcelje',
  'OFI': 'oficrete',
  'RBS': 'salzburg',
  'SCT': 'scutorreense',
  'STU': 'sksturmgraz',
  'SPA': 'spartapraha',
  'PLZ': 'viktoriaplzen',
  'SLB': 'slovanbratislava',
};

// Slugs que cambian segun la carpeta del bucket (el archivo se llama distinto
// en la carpeta de la competicion que en la de la liga domestica)
export const competitionSlugOverrides = {
  'champions-league': {
    // Completa aqui si algun archivo de champions-league se llama distinto
    // al slug de teamSlugMap. Ej: 'MIL': 'acmilan',
  },
  'europa-league': {
    'MIL': 'acmilan',
    'OMO': 'acomonia',
    'AND': 'anderlecht',
    'ARA': 'ararat',
    'AZA': 'azalkmaar',
    'B04': 'bayerleverkusen',
    'BEN': 'benfica',
    'BES': 'besiktas',
    'BOU': 'bournemouth',
    'CLT': 'celtavigo',
    'CEL': 'celtic',
    'CRY': 'crystalpalace',
    'DIN': 'dinamozagreb',
    'FER': 'ferencvaros',
    'HBS': 'hapoelbeersheva',
    'HOF': 'hoffenheim',
    'JAG': 'jagiellonia',
    'JUV': 'juventus',
    'LPO': 'lechpoznan',
    'LEV': 'levskisofia',
    'LIL': 'lillestrom',
    'LYO': 'lyon',
    'MAR': 'marseille',
    'NEC': 'necnijmegen',
    'CLJ': 'nkcelje',
    'OFI': 'oficrete',
    'OLY': 'olympiacos',
    'RSO': 'realsociedad',
    'SAL': 'salzburg',
    'TOR': 'scutorreense',
    'STU': 'sksturmgraz',
    'SPA': 'spartapraha',
    'REN': 'staderennais',
    'SUN': 'sunderland',
    'USG': 'unionsaintgilloise',
    'VPL': 'viktoriaplzen',
    'OGM': 'marseille',
  },
};

function resolveTeamSlug(teamCode, leagueSlug) {
  return competitionSlugOverrides[leagueSlug]?.[teamCode] ?? teamSlugMap[teamCode];
}

// ============================================
// MAPEO DE SELECCIONES NACIONALES (FIFA World Cup)
// ============================================
export const countrySlugMap = {
  // Europa
  'GER': 'alemania',
  'AUT': 'austria',
  'BEL': 'belgica',
  'BIH': 'bosnia',
  'CRO': 'croacia',
  'CZE': 'chequia',
  'DEN': 'dinamarca',
  'SCO': 'escocia',
  'SVN': 'eslovenia',
  'ESP': 'espana',
  'FIN': 'finlandia',
  'FRA': 'francia',
  'WAL': 'gales',
  'GRE': 'grecia',
  'NED': 'paisesbajos',
  'ISL': 'islandia',
  'ITA': 'italia',
  'ENG': 'inglaterra',
  'NIR': 'irlandadelnorte',
  'LUX': 'luxemburgo',
  'MKD': 'macedonia',
  'NOR': 'noruega',
  'POL': 'polonia',
  'POR': 'portugal',
  'RUM': 'rumania',
  'SRB': 'serbia',
  'SUI': 'suiza',
  'SWE': 'suecia',
  'TUR': 'turquia',
  'UKR': 'ucrania',

  // América
  'ARG': 'argentina',
  'BOL': 'bolivia',
  'BRA': 'brasil',
  'CAN': 'canada',
  'CHI': 'chile',
  'COL': 'colombia',
  'CRC': 'costarica',
  'CUW': 'curacao',
  'ECU': 'ecuador',
  'SLV': 'elsalvador',
  'GUA': 'guatemala',
  'HAI': 'haiti',
  'HON': 'honduras',
  'MEX': 'mexico',
  'PAN': 'panama',
  'PAR': 'paraguay',
  'PER': 'peru',
  'URU': 'uruguay',
  'USA': 'usa',
  'VEN': 'venezuela',
  'CDV': 'caboverde',

  // África
  'ALG': 'argelia',
  'CMR': 'camerun',
  'CPV': 'caboverde',
  'CIV': 'costamarfil',
  'COG': 'congo',
  'EGY': 'egipto',
  'GHA': 'ghana',
  'MDG': 'madagascar',
  'MAR': 'marruecos',
  'NGA': 'nigeria',
  'SEN': 'senegal',
  'RSA': 'sudafrica',
  'TUN': 'tunez',

  // Asia
  'IRQ': 'irak',
  'IRN': 'iran',
  'JPN': 'japon',
  'JOR': 'jordan',
  'KOR': 'coreadelsur',
  'QAT': 'qatar',
  'KSA': 'arabiasaudita',
  'UZB': 'uzbekistan',

  // Oceanía
  'AUS': 'australia',
  'NZL': 'nuevazelanda',
};

// ============================================
// MAPEO DE LIGAS (para equipos de clubes)
// ============================================
export const leagueMap = {
  // Competiciones Europeas
  // Champions y Europa tienen su propia carpeta completa en el bucket
  'Champions League': 'champions-league',
  'Europa League': 'europa-league',
  // Conference aun no tiene carpeta propia -> se resuelve con el fallback de abajo

  // España
  'La Liga': 'la-liga',
  'Copa del Rey': 'la-liga',
  'Supercopa de España': 'la-liga',

  // Inglaterra
  'Premier League': 'premier-league',
  'FA Cup': 'premier-league',
  'EFL Cup': 'premier-league',
  'Carabao Cup': 'premier-league',
  'Community Shield': 'premier-league',

  // Italia
  'Serie A': 'serie-a',
  'Coppa Italia': 'serie-a',
  'Supercoppa Italiana': 'serie-a',

  // Alemania
  'Bundesliga': 'bundesliga',
  'DFB Pokal': 'bundesliga',
  'Copa de Alemania': 'bundesliga',
  'Supercopa de Alemania': 'bundesliga',

  // Francia
  'Ligue 1': 'ligue-1',
  'Coupe de France': 'ligue-1',
  'Supercopa de Francia': 'ligue-1',
};

// ============================================
// MAPEO DE LOGOS DE LIGAS (URLs directas)
// ============================================
const themedLeagueLogoSlugs = new Map([
  ['Champions League', 'champions'],
  ['Europa League', 'europa'],
  ['Conference League', 'conference'],
]);

export function resolveLeagueLogoUrl(leagueName, theme, savedUrl) {
  const slug = themedLeagueLogoSlugs.get(leagueName);
  if (!slug) return savedUrl;

  const variant = theme === 'dark' ? 'light' : 'dark';
  return `${LEAGUE_LOGOS_BASE_URL}/${slug}_${variant}.png`;
}

export const leagueLogoUrlMap = {
  // FIFA
  'FIFA World Cup': 'https://auquyjigjceqzwpjbbff.supabase.co/storage/v1/object/public/league-logos/FIFA World Cup.png',
  'FIFA': 'https://auquyjigjceqzwpjbbff.supabase.co/storage/v1/object/public/league-logos/FIFA.png',
  'Nations League': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/9806.png',
  'Club Friendly': 'https://auquyjigjceqzwpjbbff.supabase.co/storage/v1/object/public/league-logos/clubfriendly.png',
  // Competiciones Europeas
  'Champions League': resolveLeagueLogoUrl('Champions League', 'light'),
  'Europa League': resolveLeagueLogoUrl('Europa League', 'light'),
  'Conference League': resolveLeagueLogoUrl('Conference League', 'light'),

  // España
  'La Liga': `${LEAGUE_LOGOS_BASE_URL}/espana.png`,
  'Copa del Rey': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/138.png',
  'Supercopa de España': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/139.png',

  // Inglaterra
  'Premier League': `${LEAGUE_LOGOS_BASE_URL}/inglaterra.png`,
  'FA Cup': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/132.png',
  'EFL Cup': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/133.png',
  'Carabao Cup': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/133.png',
  'Community Shield': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/247.png',

  // Italia
  'Serie A': `${LEAGUE_LOGOS_BASE_URL}/italia.png`,
  'Coppa Italia': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/141.png',
  'Supercoppa Italiana': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/222.png',

  // Alemania
  'Bundesliga': `${LEAGUE_LOGOS_BASE_URL}/alemania.png`,
  'DFB Pokal': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/209.png',
  'Copa de Alemania': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/209.png',
  'Supercopa de Alemania': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/8924.png',

  // Francia
  'Ligue 1': `${LEAGUE_LOGOS_BASE_URL}/francia.png`,
  'Coupe de France': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/134.png',
  'Supercopa de Francia': 'https://images.fotmob.com/image_resources/logo/leaguelogo/dark/207.png',
};

// Mantener compatibilidad con código antiguo
export const leagueLogoMap = {
  'Premier League': 'inglaterra',
  'La Liga': 'espana',
  'Serie A': 'italia',
  'Bundesliga': 'alemania',
  'Ligue 1': 'francia',
  'Champions League': 'champions',
  'Europa League': 'europa',
  'Conference League': 'conference',
  'Club Friendly': 'clubfriendly',
};

// ============================================
// MAPEO DE LOGOS DE PREMIOS
// ============================================
export const awardLogoMap = {
  'Ballon D Or': 'balondeor',
  'Bota De Or': 'botadeoro',
  'The Best': 'thebest',
  'Yashin': 'yashin',
  'Golden Boy': 'goldenboy',
  'Club Of The Year': 'club',
};

// ============================================
// FUNCIONES PARA LOGOS DE EQUIPOS (Clubes)
// ============================================

export function getTeamLogoUrl(supabase, leagueSlug, teamSlug) {
  const path = `leagues/${leagueSlug}/${teamSlug}.png`;
  const { data } = supabase.storage
    .from(TEAM_LOGOS_BUCKET)
    .getPublicUrl(path);
  return data.publicUrl;
}

// Ligas que tienen carpeta real de logos en el bucket
const DOMESTIC_LEAGUE_SLUGS = [
  'la-liga',
  'premier-league',
  'serie-a',
  'bundesliga',
  'ligue-1',
];

// Competiciones SIN carpeta propia — sus equipos se buscan en las ligas domesticas.
// (Champions League y Europa League ya tienen carpeta propia, ya no van aqui)
const FALLBACK_COMPETITIONS = new Set([
  'Conference League',
  'Club Friendly',
]);

// Cache en memoria para no repetir el mismo .list() varias veces por sesion
const teamLeagueCache = new Map();

/**
 * Busca en cual liga domestica vive realmente el archivo del equipo,
 * verificando la existencia real con .list() (getPublicUrl NUNCA
 * confirma que el archivo exista, siempre arma la URL igual sin importar
 * si el archivo esta ahi o no).
 * @returns {Promise<string|null>} el slug de la liga domestica, o null si no se encontro en ninguna
 */
async function findTeamLeagueSlug(supabase, teamSlug) {
  if (teamLeagueCache.has(teamSlug)) {
    return teamLeagueCache.get(teamSlug);
  }

  for (const leagueSlug of DOMESTIC_LEAGUE_SLUGS) {
    const { data, error } = await supabase.storage
      .from(TEAM_LOGOS_BUCKET)
      .list(`leagues/${leagueSlug}`, { search: `${teamSlug}.png` });

    if (!error && data && data.some(file => file.name === `${teamSlug}.png`)) {
      teamLeagueCache.set(teamSlug, leagueSlug);
      return leagueSlug;
    }
  }

  teamLeagueCache.set(teamSlug, null);
  return null;
}

export async function getLogoUrlByTeamName(supabase, teamName, leagueName) {
  // Si es FIFA, FIFA World Cup o Nations League, usar logos de selecciones nacionales
  if (leagueName === 'FIFA World Cup' || leagueName === 'FIFA' || leagueName === 'Nations League') {
    return getCountryLogoUrl(supabase, teamName);
  }

  // Conference / Club Friendly: no tienen carpeta propia, hay que verificar
  // en cual liga domestica esta realmente el archivo
  if (FALLBACK_COMPETITIONS.has(leagueName)) {
    const teamSlug = teamSlugMap[teamName];
    if (!teamSlug) {
      console.warn(`Logo de equipo no encontrado: "${teamName}"`);
      return null;
    }
    const leagueSlug = await findTeamLeagueSlug(supabase, teamSlug);
    if (!leagueSlug) {
      console.warn(`No se encontro liga domestica para "${teamName}" en "${leagueName}"`);
      return null;
    }
    return getTeamLogoUrl(supabase, leagueSlug, teamSlug);
  }

  // Liga domestica o competicion con carpeta propia (champions-league, europa-league)
  const leagueSlug = leagueMap[leagueName];
  if (!leagueSlug) {
    console.warn(`Liga no encontrada: "${leagueName}"`);
    return null;
  }

  const teamSlug = resolveTeamSlug(teamName, leagueSlug);
  if (!teamSlug) {
    console.warn(`Logo de equipo no encontrado: "${teamName}" en "${leagueName}"`);
    return null;
  }

  return getTeamLogoUrl(supabase, leagueSlug, teamSlug);
}

// ============================================
// FUNCIONES PARA LOGOS DE SELECCIONES (FIFA)
// ============================================

/**
 * Obtiene la URL pública del logo de una selección nacional
 * @param {object} supabase - Cliente de Supabase
 * @param {string} countryCode - Abreviación del país (ej: 'MEX', 'ARG')
 * @returns {string|null} URL pública del logo o null si no existe
 */
export function getCountryLogoUrl(supabase, countryCode) {
  const slug = countrySlugMap[countryCode];

  if (!slug) {
    console.warn(`⚠️ Logo de selección no encontrado: "${countryCode}"`);
    return null;
  }

  const { data } = supabase.storage
    .from(WORLD_CUP_LOGOS_BUCKET)
    .getPublicUrl(`${slug}.png`);

  return data.publicUrl;
}

/**
 * Obtiene la URL pública del logo de una selección por nombre completo
 * @param {object} supabase - Cliente de Supabase
 * @param {string} countryName - Nombre del país en español (ej: 'México', 'Paraguay')
 * @returns {string|null} URL pública del logo o null si no existe
 */
export function getCountryLogoUrlByName(supabase, countryName) {
  // Normalizar: minúsculas, sin acentos
  const normalized = countryName
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/\s+/g, '');

  // Buscar directamente por slug normalizado
  const slugValues = Object.values(countrySlugMap);
  const match = slugValues.find(slug => slug === normalized);

  if (!match) {
    console.warn(`⚠️ Logo de selección no encontrado por nombre: "${countryName}"`);
    return null;
  }

  const { data } = supabase.storage
    .from(WORLD_CUP_LOGOS_BUCKET)
    .getPublicUrl(`${match}.png`);

  return data.publicUrl;
}

// ============================================
// FUNCIONES PARA LOGOS DE LIGAS
// ============================================

export function getLeagueOptions() {
  return [...new Set([...Object.keys(leagueLogoUrlMap), ...Object.keys(leagueMap)])];
}

export function getLeagueLogoUrlDirect(leagueName) {
  const url = leagueLogoUrlMap[leagueName];

  if (!url) {
    console.warn(`⚠️ Logo de liga no encontrado: "${leagueName}"`);
    return null;
  }

  return url;
}

export function getLeagueLogoUrl(supabase, leagueSlug) {
  const path = `${leagueSlug}.png`;
  const { data } = supabase.storage
    .from(LEAGUE_LOGOS_BUCKET)
    .getPublicUrl(path);
  return data.publicUrl;
}

export function getLogoUrlByLeagueName(supabase, leagueName) {
  const directUrl = getLeagueLogoUrlDirect(leagueName);
  if (directUrl) return directUrl;

  const leagueSlug = leagueLogoMap[leagueName];
  if (!leagueSlug) {
    console.warn(`⚠️ Logo de liga no encontrado: "${leagueName}"`);
    return null;
  }
  return getLeagueLogoUrl(supabase, leagueSlug);
}

// ============================================
// FUNCIONES PARA LOGOS DE PREMIOS
// ============================================

export function getAwardLogoUrl(supabase, awardSlug) {
  const path = `${awardSlug}.png`;
  const { data } = supabase.storage
    .from(AWARD_LOGOS_BUCKET)
    .getPublicUrl(path);
  return data.publicUrl;
}

export function getLogoUrlByAwardName(supabase, awardName) {
  const awardSlug = awardLogoMap[awardName];
  if (!awardSlug) {
    console.warn(`⚠️ Logo de premio no encontrado: "${awardName}"`);
    return null;
  }
  return getAwardLogoUrl(supabase, awardSlug);
}