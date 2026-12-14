import { t, applyLang, toggleLang, currentLang } from './i18n.js';
import { h, api, session, button } from './core.js';
import * as customer from './customer.js';
import * as driver from './driver.js';
import * as laundry from './laundry.js';
import * as dispatch from './dispatch.js';
import { login, register, HOME } from './auth.js';
import { partner } from './partner.js';

const ROUTES = [
  { path: /^#\/$/, render: customer.laundries },
  { path: /^#\/partner$/, render: partner },
  { path: /^#\/login$/, render: login },
  { path: /^#\/register$/, render: register },
  { path: /^#\/book\/(\d+)$/, render: customer.book, role: 'CUSTOMER' },
  { path: /^#\/orders$/, render: customer.orders, role: 'CUSTOMER' },
  { path: /^#\/orders\/([A-Z0-9-]+)$/, render: customer.order, role: 'CUSTOMER' },
  { path: /^#\/account$/, render: customer.account, role: 'CUSTOMER' },
  { path: /^#\/driver$/, render: driver.jobs, role: 'DRIVER' },
  { path: /^#\/laundry$/, render: laundry.board, role: 'LAUNDRY_STAFF' },
  { path: /^#\/laundry\/listing$/, render: laundry.listing, role: 'LAUNDRY_STAFF' },
  { path: /^#\/dispatch$/, render: dispatch.board, role: 'DISPATCHER' }
];

const NAV = {
  CUSTOMER: [['#/', 'Laundries'], ['#/orders', 'My orders'], ['#/account', 'My account']],
  DRIVER: [['#/driver', 'My jobs']],
  LAUNDRY_STAFF: [['#/laundry', 'Orders'], ['#/laundry/listing', 'Listing']],
  DISPATCHER: [['#/dispatch', 'Dispatch board']]
};

function header() {
  const user = session.user;
  const links = user ? NAV[user.role] : [['#/', 'Laundries'], ['#/partner', 'For laundries'], ['#/login', 'Sign in']];
  document.getElementById('top').replaceChildren(
    h('a', { class: 'brand', href: user ? HOME[user.role] : '#/' }, 'Ghasla Go', h('small', { lang: 'ar' }, 'غَسْلَة جو')),
    h('nav', { class: 'nav' },
      links.map(([href, label]) => h('a', { class: 'btn small ' + (location.hash === href ? '' : 'ghost'), href }, t(label))),
      user ? button(t('Sign out'), async () => {
        await api('/auth/logout', { method: 'POST' }).catch(() => {});
        session.clear();
        location.hash = '#/login';
      }, 'ghost small') : null,
      button(currentLang() === 'ar' ? 'English' : 'العربية', () => { toggleLang(); route(); }, 'ghost small')));
}

let turn = 0;

async function route() {
  const mine = ++turn;
  const hash = location.hash || '#/';
  const match = ROUTES.find(r => r.path.test(hash));
  const user = session.user;
  header();
  document.getElementById('offline').hidden = true;
  if (!match || (match.role && match.role !== user?.role)) {
    location.hash = user ? HOME[user.role] : (match ? '#/login' : '#/');
    return;
  }
  // Render into a detached container so a slow page cannot overwrite a newer one.
  const view = document.getElementById('view');
  const box = h('div');
  view.replaceChildren(box);
  try {
    await match.render(box, hash.match(match.path)[1]);
  } catch (error) {
    if (mine === turn) box.replaceChildren(h('div', { class: 'alert' }, error.message));
  }
}

applyLang();
window.addEventListener('hashchange', route);
route();
