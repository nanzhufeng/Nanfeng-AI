import { appearanceProjection } from './desktop-parity-preferences.mjs';

const SURFACES = Object.freeze({
  light: Object.freeze({
    page: '#f7f7f7', settingsPage: '#fafafa', drawerBase: '#f5f5f5', drawerQuickAction: '#ebeeec',
    foreground: '#ffffff', assistant: '#f7f8f7', system: '#f2f4f3', searchPage: '#edeeee',
    searchControl: '#e1e4e2', body: '#1e2925', secondary: '#64706b', placeholder: '#a7aeaa',
    border: '#d8deda', divider: '#d8deda',
  }),
  dark: Object.freeze({
    page: '#2c2c2c', settingsPage: '#262626', drawerBase: '#323232', drawerQuickAction: '#454545',
    foreground: '#484848', assistant: '#373737', system: '#404040', searchPage: '#303030',
    searchControl: '#454545', body: '#f5f5f2', secondary: '#c9cbc8', placeholder: '#9ea19e',
    border: '#5e5e5e', divider: '#5a5a5a',
  }),
});

const DARK_ACCENT_SURFACES = Object.freeze({
  orange: Object.freeze({ soft: '#5a4031', bubble: '#5d4031' }),
  blue: Object.freeze({ soft: '#34475b', bubble: '#354654' }),
  black: Object.freeze({ soft: '#3d403e', bubble: '#393d3a' }),
  green: Object.freeze({ soft: '#354d43', bubble: '#344b42' }),
  yellow: Object.freeze({ soft: '#51472d', bubble: '#50462d' }),
  pink: Object.freeze({ soft: '#593e4b', bubble: '#573d49' }),
  purple: Object.freeze({ soft: '#493e5b', bubble: '#493e59' }),
});

const CSS_VARIABLES = Object.freeze({
  page: '--page-background', settingsPage: '--settings-page-background', drawerBase: '--drawer-base-surface',
  drawerQuickAction: '--drawer-quick-action-surface', foreground: '--foreground-surface',
  assistant: '--assistant-surface', system: '--system-surface', searchPage: '--search-page-surface',
  searchControl: '--search-control-surface', body: '--body-text', secondary: '--secondary-text',
  placeholder: '--input-placeholder-text', border: '--neutral-border', divider: '--subtle-divider',
});

const CONTROL_SURFACES = Object.freeze({
  light: Object.freeze({ selected: '#e8e8e8', hover: '#efefef', pressed: '#d4d4d4', focus: '#dddddd' }),
  dark: Object.freeze({ selected: '#505050', hover: '#575757', pressed: '#616161', focus: '#656565' }),
});

const colorChannels = hex => hex.slice(1).match(/../g).map(channel => parseInt(channel, 16));

function readableControlAccent(accent, backgrounds, dark) {
  const luminance = channels => channels.map(channel => {
    const value = channel / 255;
    return value <= .04045 ? value / 12.92 : ((value + .055) / 1.055) ** 2.4;
  }).reduce((sum, value, index) => sum + value * [.2126, .7152, .0722][index], 0);
  const original = colorChannels(accent);
  const surfaces = Object.values(backgrounds).map(color => luminance(colorChannels(color)));
  for (let step = 0; step <= 100; step++) {
    const channels = original.map(channel => Math.round(channel + ((dark ? 255 : 0) - channel) * step / 100));
    const text = luminance(channels);
    if (surfaces.every(surface => (Math.max(text, surface) + .05) / (Math.min(text, surface) + .05) >= 4.55)) {
      return `#${channels.map(channel => channel.toString(16).padStart(2, '0')).join('')}`;
    }
  }
  return dark ? '#ffffff' : '#000000';
}

function searchCardColors(foreground, accent) {
  const base = colorChannels(foreground);
  const tint = colorChannels(accent);
  const mix = amount => '#' + base.map((channel, index) =>
    Math.round(channel + (tint[index] - channel) * amount).toString(16).padStart(2, '0')).join('');
  return { highlight: mix(.04), pressed: mix(.07), 'highlight-border': mix(.24) };
}

export function desktopThemeProjection(value = {}, prefersDark = false) {
  const projection = appearanceProjection(value, prefersDark);
  const resolvedMode = projection.dark ? 'dark' : 'light';
  const darkAccent = DARK_ACCENT_SURFACES[projection.appearance.themeColor] || DARK_ACCENT_SURFACES.orange;
  const controls = CONTROL_SURFACES[resolvedMode];
  return {
    ...projection,
    resolvedMode,
    surfaces: SURFACES[resolvedMode],
    accentSoft: projection.dark ? darkAccent.soft : projection.theme.soft,
    userBubble: projection.dark ? darkAccent.bubble : projection.theme.bubble,
    controls,
    controlAccentText: readableControlAccent(projection.theme.accent, controls, projection.dark),
    // Project opaque colors for WebView2 versions without CSS color-mix().
    searchCards: searchCardColors(SURFACES[resolvedMode].foreground, projection.theme.accent),
  };
}

export function applyDesktopThemeToRoot(root, value = {}, prefersDark = false) {
  const projection = desktopThemeProjection(value, prefersDark);
  const windows = /^win/i.test(root.ownerDocument?.defaultView?.navigator?.platform ?? '');
  root.dataset.appearanceMode = projection.resolvedMode;
  root.dataset.appearancePreference = projection.appearance.mode;
  root.dataset.fontSize = projection.appearance.fontSize;
  root.dataset.themeColor = projection.appearance.themeColor;
  root.dataset.desktopTypography = windows ? 'windows' : 'default';
  root.style.colorScheme = projection.resolvedMode;
  root.style.setProperty('--app-font-scale', String(projection.fontScale * (windows ? 1.08 : 1)));
  root.style.setProperty('--accent-orange', projection.theme.accent);
  root.style.setProperty('--accent-orange-hover', projection.theme.hover);
  root.style.setProperty('--accent-orange-pressed', projection.theme.pressed);
  root.style.setProperty('--accent-orange-soft', projection.accentSoft);
  root.style.setProperty('--accent-subtle-border', projection.theme.border);
  root.style.setProperty('--user-message-bubble', projection.userBubble);
  root.style.setProperty('--control-accent-text', projection.controlAccentText);
  for (const [state, surface] of Object.entries(projection.controls)) root.style.setProperty(`--control-${state}-surface`, surface);
  for (const [state, color] of Object.entries(projection.searchCards)) root.style.setProperty(`--search-card-${state}`, color);
  for (const [key, cssName] of Object.entries(CSS_VARIABLES)) root.style.setProperty(cssName, projection.surfaces[key]);
  root.style.setProperty('--chat-text', projection.surfaces.body);
  root.style.setProperty('--chat-muted', projection.surfaces.secondary);
  root.style.setProperty('--chat-border', projection.surfaces.border);
  root.style.setProperty('--chat-sidebar', projection.surfaces.drawerBase);
  return projection;
}
