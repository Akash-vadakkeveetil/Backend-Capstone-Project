(() => {
  'use strict';

  // ---------- tiny helpers (all text goes through textContent, never innerHTML) ----------
  const $ = (sel, root = document) => root.querySelector(sel);
  const money = (n) => '\u20B9' + Number(n).toLocaleString('en-IN', { minimumFractionDigits: 0, maximumFractionDigits: 2 });
  const fmtDate = (d) => new Date(d).toLocaleDateString('en-IN', { weekday: 'short', day: '2-digit', month: 'short' });
  const fmtDateTime = (d) => new Date(d).toLocaleString('en-IN');

  function h(tag, props, ...kids) {
    const el = document.createElement(tag);
    for (const [k, v] of Object.entries(props || {})) {
      if (v === null || v === undefined || v === false) continue;
      if (k === 'class') el.className = v;
      else if (k === 'text') el.textContent = v;
      else if (k.startsWith('on')) el.addEventListener(k.slice(2).toLowerCase(), v);
      else if (k === 'href' && !/^(#|\/)/.test(String(v))) continue; // only same-site links
      else el.setAttribute(k, v === true ? '' : v);
    }
    for (const kid of kids.flat(Infinity)) {
      if (kid === null || kid === undefined || kid === false) continue;
      el.append(kid.nodeType ? kid : document.createTextNode(String(kid)));
    }
    return el;
  }
  const clear = (el) => { while (el.firstChild) el.removeChild(el.firstChild); };

  let toastTimer;
  function toast(msg, isError) {
    const t = $('#toast');
    t.textContent = msg;
    t.className = 'toast' + (isError ? ' error' : '');
    t.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.hidden = true; }, 3500);
  }

  // ---------- session + API ----------
  const store = {
    get token() { return sessionStorage.getItem('bw_token'); },
    set token(v) { v ? sessionStorage.setItem('bw_token', v) : sessionStorage.removeItem('bw_token'); },
  };
  const state = { user: null, cartCount: 0, filters: { categoryId: '', q: '', language: '', format: '', maxPrice: '', sort: 'relevance' } };

  class ApiError extends Error {
    constructor(status, body) {
      super((body && body.detail) || 'Request failed');
      this.status = status;
      this.code = body && body.code;
      this.errors = (body && body.errors) || [];
    }
  }

  async function api(method, path, body) {
    const headers = {};
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (store.token) headers.Authorization = 'Bearer ' + store.token;
    const res = await fetch('/api/v1' + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    if (res.status === 204) return null;
    let data = null;
    try { data = await res.json(); } catch (_) { /* empty body */ }
    if (res.status === 401 && store.token) { store.token = null; state.user = null; renderNav(); }
    if (!res.ok) throw new ApiError(res.status, data);
    return data;
  }

  const needLogin = () => { if (!store.token) { location.hash = '#/login'; return true; } return false; };
  const errText = (e) => (e instanceof ApiError
    ? (e.errors.length ? e.errors.map((x) => x.field + ': ' + x.message).join('; ') : e.message)
    : 'Something went wrong. Please try again.');

  async function refreshUser() {
    if (!store.token) { state.user = null; state.cartCount = 0; return; }
    try {
      state.user = await api('GET', '/users/me');
      state.cartCount = (await api('GET', '/cart')).itemCount;
    } catch (_) { state.user = null; state.cartCount = 0; }
  }

  // ---------- shared components ----------
  function cover(book, size) {
    const n = (book.id || 0) % 8;
    return h('div', { class: `cover c${n} ${size || ''}`, 'aria-hidden': 'true' },
      h('div', { class: 'ca', text: '' }),
      h('div', { class: 'ct', text: book.title }),
      h('div', { class: 'ca', text: book.author || '' }));
  }

  function bookCard(b, small) {
    return h('a', { class: 'book-card', href: '#/book/' + b.id },
      cover(b, small ? 'small' : ''),
      h('div', {},
        h('div', { class: 'bt', text: b.title }),
        h('div', { class: 'by', text: 'by ' + b.author }),
        h('div', { class: 'fmt', text: b.format ? b.format.charAt(0) + b.format.slice(1).toLowerCase() : '' }),
        h('div', { class: 'cats-line', text: (b.categories || []).join(', ') }),
        h('div', { class: 'price', text: money(b.price) }),
        b.estimatedDeliveryDate ? h('div', { class: 'deliv', text: 'Delivery by ' + fmtDate(b.estimatedDeliveryDate) }) : null));
  }

  function bookRow(title, books) {
    return h('section', {},
      h('h2', { class: 'row-title', text: title }),
      books.length ? h('div', { class: 'grid' }, books.map((b) => bookCard(b))) : h('p', { class: 'empty', text: 'Nothing here yet.' }));
  }

  function field(label, id, attrs) {
    return h('div', { class: 'field' }, h('label', { for: id, text: label }), h('input', { id, ...attrs }));
  }

  // ---------- nav ----------
  function renderNav() {
    const nav = $('#nav');
    clear(nav);
    nav.append(
      h('a', { class: 'brand', href: '#/', text: 'Book Worm' }),
      h('a', { href: '#/orders', text: 'My Orders' }),
      h('a', { href: '#/wishlist', text: 'My Wishlist' }),
      h('span', { class: 'spacer' }));
    const cart = h('a', { href: '#/cart', 'aria-label': 'Cart' }, 'Cart');
    if (state.cartCount > 0) cart.append(h('span', { class: 'badge', text: String(state.cartCount) }));
    nav.append(cart);
    if (state.user) {
      nav.append(
        h('span', { class: 'who', text: `${state.user.firstName} \u00B7 ${state.user.giftPoints} pts` }),
        h('button', { class: 'link', onclick: logout, text: 'Log out' }));
    } else {
      nav.append(h('a', { href: '#/login', text: 'Log in' }), h('a', { href: '#/register', text: 'Register' }));
    }
  }

  async function logout() {
    store.token = null; state.user = null; state.cartCount = 0;
    renderNav(); location.hash = '#/'; toast('Logged out');
  }

  // ---------- views ----------
  const app = () => $('#app');
  const mount = (...nodes) => { const a = app(); clear(a); a.append(...nodes); window.scrollTo(0, 0); };

  async function viewHome() {
    const f = state.filters;
    const [cats, pubs] = await Promise.all([api('GET', '/categories'), api('GET', '/publishers')]);
    const sidebar = h('ul', { class: 'cats' },
      h('li', {}, h('button', { class: 'cat' + (f.categoryId === '' ? ' active' : ''), onclick: () => { f.categoryId = ''; viewHome(); }, text: 'All' })),
      cats.map((c) => h('li', {}, h('button', {
        class: 'cat' + (String(f.categoryId) === String(c.id) ? ' active' : ''),
        onclick: () => { f.categoryId = c.id; viewHome(); }, text: c.name,
      }))));

    const q = h('input', { id: 'q', type: 'search', placeholder: 'Search you want to read here', maxlength: '100', value: f.q, 'aria-label': 'Search' });
    const lang = h('select', { 'aria-label': 'Language' }, ['', 'English'].map((v) => h('option', { value: v, selected: f.language === v, text: v || 'Language: All' })));
    const fmt = h('select', { 'aria-label': 'Format' }, [['', 'Format: All'], ['PAPERBACK', 'Paperback'], ['HARDCOVER', 'Hardcover'], ['EBOOK', 'eBook']]
      .map(([v, t]) => h('option', { value: v, selected: f.format === v, text: t })));
    const price = h('select', { 'aria-label': 'Price range' }, [['', 'Price: All'], ['150', 'Up to \u20B9150'], ['300', 'Up to \u20B9300'], ['500', 'Up to \u20B9500']]
      .map(([v, t]) => h('option', { value: v, selected: f.maxPrice === v, text: t })));
    const sort = h('select', { 'aria-label': 'Sort by' }, [['relevance', 'Sort: Relevance'], ['price_asc', 'Price: low to high'], ['price_desc', 'Price: high to low'], ['newest', 'Newest']]
      .map(([v, t]) => h('option', { value: v, selected: f.sort === v, text: t })));
    const brand = h('select', { 'aria-label': 'Brand' }, [h('option', { value: '', text: 'Brand: All' }),
      pubs.map((p) => h('option', { value: p.id, selected: String(f.publisherId) === String(p.id), text: p.name }))]);

    const apply = () => {
      f.q = q.value.trim(); f.language = lang.value; f.format = fmt.value; f.maxPrice = price.value;
      f.sort = sort.value; f.publisherId = brand.value; viewHome();
    };
    [lang, fmt, price, sort, brand].forEach((s) => s.addEventListener('change', apply));
    q.addEventListener('keydown', (e) => { if (e.key === 'Enter') apply(); });

    const content = h('div', {});
    const filterBar = h('div', { class: 'filters' }, q, lang, fmt, price, brand, sort);
    const filtered = f.q || f.categoryId !== '' || f.language || f.format || f.maxPrice || f.publisherId || f.sort !== 'relevance';

    mount(h('div', { class: 'layout' }, sidebar, h('div', {}, filterBar, content)));
    content.append(h('p', { class: 'empty', text: 'Loading\u2026' }));

    try {
      if (filtered) {
        const p = new URLSearchParams({ size: '24', sort: f.sort });
        if (f.q) p.set('q', f.q);
        if (f.categoryId !== '') p.set('categoryId', f.categoryId);
        if (f.publisherId) p.set('publisherId', f.publisherId);
        if (f.language) p.set('language', f.language);
        if (f.format) p.set('format', f.format);
        if (f.maxPrice) p.set('maxPrice', f.maxPrice);
        const res = await api('GET', '/books?' + p);
        clear(content);
        content.append(bookRow(`Results (${res.totalElements})`, res.content));
      } else {
        const [rec, best, fresh] = await Promise.all([api('GET', '/books/recommended'), api('GET', '/books/bestsellers'), api('GET', '/books/new-launches')]);
        clear(content);
        content.append(bookRow('Recommended for You', rec.slice(0, 3)), bookRow('Bestsellers this Month', best.slice(0, 3)), bookRow('New Launches', fresh.slice(0, 3)));
      }
    } catch (e) { clear(content); content.append(h('p', { class: 'err', text: errText(e) })); }
  }

  async function viewBook(id) {
    const [b, related, reviews] = await Promise.all([api('GET', '/books/' + id), api('GET', `/books/${id}/related`), api('GET', `/books/${id}/reviews`)]);
    const msg = h('p', { class: 'err' });
    const reviewForm = state.user ? buildReviewForm(id, msg) : h('p', { class: 'muted' }, h('a', { href: '#/login', text: 'Log in' }), ' to leave a review.');

    mount(h('div', { class: 'book-page' },
      h('div', {}, cover(b, 'big')),
      h('div', {},
        h('div', { class: 'muted' }, h('a', { href: '#/', text: 'Home' }), ' / ', (b.categories || []).join(', ') || 'Books'),
        h('h1', { text: b.title }),
        h('div', { class: 'by', text: 'by ' + b.author }),
        h('p', { class: 'desc', text: b.description || '' }),
        h('div', { class: 'muted', text: `Published by: ${b.publisher} \u00B7 ${b.format.charAt(0) + b.format.slice(1).toLowerCase()}` }),
        h('div', { class: 'price', text: money(b.price) }),
        h('div', { class: 'deliv', text: 'Delivery by ' + fmtDate(b.estimatedDeliveryDate) }),
        h('div', { class: 'actions' },
          h('button', { class: 'btn', disabled: !b.inStock, text: b.inStock ? 'Add to Cart' : 'Out of stock', onclick: () => addToCart(b.id) }),
          h('button', { class: 'btn secondary', text: 'Add to Wishlist', onclick: () => addToWishlist(b.id) })),
        h('div', { class: 'stats' },
          h('span', {}, h('b', { text: 'Language' }), b.language),
          h('span', {}, h('b', { text: 'Rating' }), h('span', { class: 'stars', text: b.averageRating ? '\u2605'.repeat(Math.round(b.averageRating)) + ` ${b.averageRating}` : 'No ratings yet' })),
          h('span', {}, h('b', { text: 'Sold' }), `${b.unitsSold} copies sold`)),
        h('h2', { text: 'About the writer' }),
        h('p', { class: 'desc', text: `${b.author}${b.authorBio ? ' \u2014 ' + b.authorBio : ''}` }),
        h('h2', { text: 'Reviews' }),
        reviewForm, msg,
        reviews.length ? reviews.map((r) => h('div', { class: 'review' },
          h('b', { text: r.reviewer }), ' ', h('span', { class: 'stars', text: '\u2605'.repeat(r.rating) }),
          h('div', { text: r.comment || '' }))) : h('p', { class: 'empty', text: 'No reviews yet.' })),
      h('aside', { class: 'related' }, h('h2', { text: 'Related Reads' }), related.map((r) => bookCard(r, true)))));
  }

  function buildReviewForm(bookId, msg) {
    const rating = h('select', { id: 'rating', 'aria-label': 'Rating' }, [5, 4, 3, 2, 1].map((n) => h('option', { value: n, text: '\u2605'.repeat(n) })));
    const comment = h('textarea', { id: 'comment', maxlength: '100', placeholder: 'Leave your review (max 100 characters)', 'aria-label': 'Review' });
    return h('div', { class: 'panel' }, comment, h('div', { class: 'inline' }, h('div', { class: 'field' }, rating),
      h('button', { class: 'btn', text: 'Submit', onclick: async () => {
        msg.textContent = '';
        try { await api('POST', `/books/${bookId}/reviews`, { rating: Number(rating.value), comment: comment.value.trim() || null }); toast('Review added'); viewBook(bookId); }
        catch (e) { msg.textContent = errText(e); }
      } })));
  }

  async function addToCart(bookId) {
    if (needLogin()) return;
    try { const c = await api('POST', '/cart/items', { bookId, quantity: 1 }); state.cartCount = c.itemCount; renderNav(); toast('Added to cart'); }
    catch (e) { toast(errText(e), true); }
  }
  async function addToWishlist(bookId) {
    if (needLogin()) return;
    try { await api('PUT', '/wishlist/' + bookId); toast('Added to wishlist'); } catch (e) { toast(errText(e), true); }
  }

  async function viewWishlist() {
    if (needLogin()) return;
    const items = await api('GET', '/wishlist');
    mount(h('h1', { text: 'My Wishlist' }), items.length
      ? h('div', { class: 'grid' }, items.map((b) => h('div', {}, bookCard(b), h('button', { class: 'btn secondary small', text: 'Remove', onclick: async () => { await api('DELETE', '/wishlist/' + b.id); viewWishlist(); } }))))
      : h('p', { class: 'empty', text: 'Your wishlist is empty.' }));
  }

  // ---------- cart ----------
  async function viewCart() {
    if (needLogin()) return;
    const c = await api('GET', '/cart');
    state.cartCount = c.itemCount; renderNav();
    if (!c.items.length) { mount(h('h1', { text: 'Shopping Cart' }), h('p', { class: 'empty' }, 'Your cart is empty. ', h('a', { href: '#/', text: 'Browse books' }))); return; }
    const setQty = async (id, q) => { try { await api('PUT', `/cart/items/${id}`, { quantity: q }); viewCart(); } catch (e) { toast(errText(e), true); } };
    mount(h('h1', { text: 'Shopping Cart' }),
      h('div', { class: 'panel' }, c.items.map((l) => h('div', { class: 'cart-line' },
        cover(l.book, 'small'),
        h('div', {}, h('a', { href: '#/book/' + l.book.id, text: l.book.title }), h('div', { class: 'by', text: l.book.author }),
          h('div', { class: 'qty' },
            h('button', { 'aria-label': 'Decrease', onclick: () => (l.quantity > 1 ? setQty(l.book.id, l.quantity - 1) : removeLine(l.book.id)), text: '\u2212' }),
            h('span', { text: String(l.quantity) }),
            h('button', { 'aria-label': 'Increase', onclick: () => setQty(l.book.id, l.quantity + 1), text: '+' }),
            h('button', { class: 'link', onclick: () => removeLine(l.book.id), text: 'Remove' }))),
        h('div', { class: 'price', text: money(l.lineTotal) })))),
      h('div', { class: 'sum total' }, h('span', { text: 'Subtotal' }), h('span', { text: money(c.subtotal) })),
      h('div', { class: 'actions' }, h('a', { class: 'btn', href: '#/checkout', text: 'Proceed to checkout' })),
      c.recommendations.length ? bookRow('Recommended based on your order history', c.recommendations) : null);
  }
  async function removeLine(id) { await api('DELETE', '/cart/items/' + id); viewCart(); }

  // ---------- checkout ----------
  async function viewCheckout() {
    if (needLogin()) return;
    const [cart, addrs] = await Promise.all([api('GET', '/cart'), api('GET', '/addresses')]);
    if (!cart.items.length) { location.hash = '#/cart'; return; }
    const err = h('p', { class: 'err' });
    const sel = h('select', { id: 'addr', 'aria-label': 'Saved address' }, [h('option', { value: '', text: 'Enter a new address' }),
      addrs.map((a) => h('option', { value: a.id, selected: a.defaultAddress, text: `${a.firstName} ${a.lastName}, ${a.line1}, ${a.city} ${a.pin}` }))]);
    const me = state.user;
    const f = {};
    const inp = (label, id, extra = {}, wide) => { const el = h('input', { id, ...extra }); f[id] = el; return h('div', { class: 'field' + (wide ? ' wide' : '') }, h('label', { for: id, text: label }), el); };
    const form = h('div', { class: 'form-grid' },
      inp('First Name', 'firstName', { maxlength: '100', autocomplete: 'given-name' }), inp('Last Name', 'lastName', { maxlength: '100', autocomplete: 'family-name' }),
      inp('Phone Number', 'phone', { maxlength: '20', autocomplete: 'tel' }),
      inp('Address', 'line1', { maxlength: '255', autocomplete: 'address-line1' }, true), inp('Address Line 2', 'line2', { maxlength: '255' }),
      inp('City', 'city', { maxlength: '100' }), inp('State', 'state', { maxlength: '100' }), inp('Pin', 'pin', { maxlength: '6', inputmode: 'numeric', placeholder: '000000' }),
      inp('E-mail', 'email', { type: 'email', maxlength: '255', autocomplete: 'email', value: me ? me.email : '' }, true),
      inp('Country', 'country', { maxlength: '100', value: 'India' }));
    const coupon = h('input', { id: 'coupon', placeholder: 'Apply Coupon (try SAVE100)', maxlength: '40', 'aria-label': 'Coupon' });
    const points = h('input', { id: 'points', type: 'number', min: '0', value: '0', 'aria-label': 'Gift points to redeem' });
    const summary = h('div', {});

    const refreshQuote = async () => {
      err.textContent = '';
      try {
        const t = await api('POST', '/orders/quote', { couponCode: coupon.value.trim() || null, giftPointsToRedeem: Number(points.value) || 0 });
        clear(summary);
        summary.append(
          h('div', { class: 'sum' }, h('span', { text: `Price (${cart.itemCount} items)` }), h('span', { text: money(t.price) })),
          h('div', { class: 'sum' }, h('span', { text: 'Tax' }), h('span', { text: money(t.tax) })),
          h('div', { class: 'sum' }, h('span', { text: 'Delivery Charges' }), h('span', { text: t.deliveryCharge > 0 ? money(t.deliveryCharge) : 'Free' })),
          t.couponDiscount > 0 ? h('div', { class: 'sum' }, h('span', { text: 'Discount' }), h('span', { text: '\u2212' + money(t.couponDiscount) })) : null,
          t.giftPointsDiscount > 0 ? h('div', { class: 'sum' }, h('span', { text: 'Gift points' }), h('span', { text: '\u2212' + money(t.giftPointsDiscount) })) : null,
          h('div', { class: 'sum total' }, h('span', { text: 'Total Amount' }), h('span', { text: money(t.total) })));
      } catch (e) { err.textContent = errText(e); }
    };

    const place = async () => {
      err.textContent = '';
      try {
        let addressId = sel.value;
        if (!addressId) {
          const body = {}; for (const k of ['firstName', 'lastName', 'email', 'phone', 'line1', 'line2', 'city', 'state', 'pin', 'country']) body[k] = f[k].value.trim() || null;
          body.defaultAddress = addrs.length === 0;
          addressId = (await api('POST', '/addresses', body)).id;
        }
        const order = await api('POST', '/orders', { addressId: Number(addressId), couponCode: coupon.value.trim() || null, giftPointsToRedeem: Number(points.value) || 0 });
        location.hash = '#/pay/' + order.id;
      } catch (e) { err.textContent = errText(e); }
    };

    sel.addEventListener('change', () => { form.hidden = sel.value !== ''; });
    form.hidden = sel.value !== '';
    coupon.addEventListener('change', refreshQuote); points.addEventListener('change', refreshQuote);

    mount(h('div', { class: 'breadcrumb muted' }, h('a', { href: '#/cart', text: 'Cart' }), ' / Checkout'),
      h('h1', { text: 'Shopping Cart' }),
      h('div', { class: 'panel' }, cart.items.map((l) => h('div', { class: 'cart-line' }, cover(l.book, 'small'),
        h('div', {}, h('div', { text: l.book.title }), h('div', { class: 'by', text: l.book.author }), h('div', { class: 'muted', text: 'Qty ' + l.quantity })),
        h('div', { class: 'price', text: money(l.lineTotal) })))),
      h('div', { class: 'two' },
        h('div', { class: 'panel' }, h('h3', { text: 'Address' }), h('div', { class: 'field' }, h('label', { for: 'addr', text: 'Use Saved Address' }), sel), form),
        h('div', { class: 'panel' }, h('h3', { text: 'Grand Total' }), summary,
          h('div', { class: 'inline' }, h('div', { class: 'field' }, coupon), h('button', { class: 'btn small', text: 'Apply', onclick: refreshQuote })),
          h('div', { class: 'field' }, h('label', { for: 'points', text: `Redeem gift points (you have ${me ? me.giftPoints : 0})` }), points),
          err, h('button', { class: 'btn', text: 'Pay Now', onclick: place }))));
    refreshQuote();
  }

  // ---------- payment ----------
  async function viewPay(orderId) {
    if (needLogin()) return;
    const order = await api('GET', '/orders/' + orderId);
    if (order.status !== 'PENDING_PAYMENT') { location.hash = '#/orders'; return; }
    let method = 'CREDIT_CARD';
    const err = h('p', { class: 'err' });
    const formBox = h('div', { class: 'pay-form' });
    const tabs = h('div', { class: 'tabs', role: 'tablist' });
    const methods = [['CREDIT_CARD', 'Credit Card'], ['DEBIT_CARD', 'Debit card'], ['UPI', 'UPI'], ['WALLET', 'Wallet']];

    const draw = () => {
      clear(tabs); clear(formBox); err.textContent = '';
      methods.forEach(([m, label]) => tabs.append(h('button', { class: 'tab' + (m === method ? ' active' : ''), role: 'tab', 'aria-selected': String(m === method), onclick: () => { method = m; draw(); }, text: label })));
      const isCard = method === 'CREDIT_CARD' || method === 'DEBIT_CARD';
      if (isCard) {
        formBox.append(
          field('Card Number', 'cardNumber', { placeholder: 'XXXX-XXXX-XXXX-XXXX', inputmode: 'numeric', autocomplete: 'cc-number', maxlength: '23' }),
          field('Name on Card', 'nameOnCard', { placeholder: 'Name', autocomplete: 'cc-name', maxlength: '100' }),
          h('div', { class: 'inline' }, field('CVV', 'cvv', { placeholder: 'XXX', type: 'password', inputmode: 'numeric', autocomplete: 'cc-csc', maxlength: '4' }),
            field('Date of Expiry', 'expiry', { placeholder: 'MM/YYYY', autocomplete: 'cc-exp', maxlength: '7' })));
      } else if (method === 'UPI') {
        formBox.append(field('UPI ID', 'upiId', { placeholder: 'name@bank', maxlength: '100' }));
      } else {
        formBox.append(h('p', { class: 'muted', text: 'Pay using your Book Worm wallet.' }));
      }
      formBox.append(err, h('button', { class: 'btn', id: 'payBtn', text: 'Pay Now', onclick: submit }));
    };

    const submit = async () => {
      const btn = $('#payBtn'); err.textContent = ''; btn.disabled = true;
      const val = (id) => { const el = $('#' + id); return el ? el.value.trim() : null; };
      try {
        const res = await api('POST', `/orders/${orderId}/payments`, {
          method, cardNumber: val('cardNumber'), nameOnCard: val('nameOnCard'), cvv: val('cvv'), expiry: val('expiry'), upiId: val('upiId'),
        });
        state.cartCount = 0; await refreshUser(); renderNav();
        sessionStorage.setItem('bw_last_order', JSON.stringify({ items: res.order.items, ref: res.transactionRef }));
        location.hash = '#/confirmed/' + orderId;
      } catch (e) { err.textContent = errText(e); btn.disabled = false; }
    };

    mount(h('div', { class: 'stage' }, h('div', { class: 'pay-box' },
      h('div', { class: 'pay-head' }, h('span', { text: 'Complete Payment' }), h('b', { text: 'Payable Amount: ' + money(order.totals.total) })),
      h('div', { class: 'pay-body' }, tabs, formBox))));
    draw();
  }

  function viewConfirmed(orderId) {
    let last = null;
    try { last = JSON.parse(sessionStorage.getItem('bw_last_order') || 'null'); } catch (_) { /* ignore */ }
    const items = (last && last.items) || [];
    mount(h('div', { class: 'stage' }, h('div', { class: 'confirm' },
      h('div', { class: 'tick', 'aria-hidden': 'true', text: '\u2713' }),
      h('p', { text: 'Your purchase of the following reads is successful' }),
      last && last.ref ? h('p', { class: 'muted', text: `Order #${orderId} \u00B7 Ref ${last.ref}` }) : h('p', { class: 'muted', text: `Order #${orderId}` }),
      h('div', { class: 'lines' }, items.map((i) => h('div', { class: 'book-card' }, cover({ id: i.bookId, title: i.title }, 'small'),
        h('div', {}, h('div', { class: 'bt', text: i.title }), h('div', { class: 'price', text: money(i.unitPrice) }), h('div', { class: 'deliv', text: 'Qty ' + i.quantity }))))),
      h('div', { class: 'btns' }, h('a', { class: 'btn', href: '#/', text: 'Continue your Shopping' }), h('a', { class: 'btn secondary', href: '#/orders', text: 'View my orders' })))));
  }

  // ---------- orders ----------
  async function viewOrders() {
    if (needLogin()) return;
    const page = await api('GET', '/orders?size=20');
    const body = page.content.length ? page.content.map(orderCard) : h('p', { class: 'empty', text: 'You have no orders yet.' });
    mount(h('h1', { text: 'My Orders' }), body);
  }

  function orderCard(o) {
    const err = h('span', { class: 'err' });
    const btns = h('div', { class: 'btns' });
    btns.append(h('button', { class: 'btn secondary small', text: 'Buy it again', onclick: async () => { try { const c = await api('POST', `/orders/${o.id}/buy-again`); state.cartCount = c.itemCount; renderNav(); location.hash = '#/cart'; } catch (e) { err.textContent = errText(e); } } }));
    if (o.status === 'PENDING_PAYMENT') btns.append(h('a', { class: 'btn small', href: '#/pay/' + o.id, text: 'Pay now' }));
    if (o.status === 'PENDING_PAYMENT' || o.cancellableUntil) {
      btns.append(h('button', { class: 'btn danger small', text: 'Cancel order', onclick: async () => {
        if (!window.confirm('Cancel this order?')) return;
        try { await api('POST', `/orders/${o.id}/cancel`); await refreshUser(); renderNav(); toast('Order cancelled'); viewOrders(); } catch (e) { err.textContent = errText(e); }
      } }));
    }
    if (o.status === 'CONFIRMED') btns.append(h('a', { class: 'btn secondary small', href: '#/shipment/' + o.id, text: 'Track shipment' }));
    btns.append(err);
    return h('div', { class: 'order' },
      h('div', { class: 'order-head' }, h('div', {}, h('b', { text: 'Order #' + o.id }), ' ', h('span', { class: 'status ' + o.status, text: o.status.replace('_', ' ') })),
        h('div', { class: 'muted', text: fmtDateTime(o.createdAt) })),
      h('ul', {}, o.items.map((i) => h('li', {}, `${i.title} \u00D7 ${i.quantity} \u2014 ${money(i.unitPrice * i.quantity)}`))),
      h('div', { class: 'sum total' }, h('span', { text: 'Total' }), h('span', { text: money(o.totals.total) })),
      o.cancellableUntil ? h('p', { class: 'muted', text: 'Can be cancelled until ' + fmtDateTime(o.cancellableUntil) }) : null,
      btns);
  }

  async function viewShipment(orderId) {
    if (needLogin()) return;
    const s = await api('GET', `/orders/${orderId}/shipment`);
    mount(h('h1', { text: 'Shipment for order #' + orderId }),
      h('div', { class: 'panel' }, h('div', { class: 'sum' }, h('span', { text: 'Status' }), h('b', { text: s.status })),
        h('div', { class: 'sum' }, h('span', { text: 'Estimated delivery' }), h('b', { text: fmtDate(s.estimatedDeliveryDate) }))),
      h('a', { class: 'btn secondary', href: '#/orders', text: 'Back to orders' }));
  }

  // ---------- auth ----------
  function authForm(kind) {
    const err = h('p', { class: 'err' });
    const isReg = kind === 'register';
    const els = {
      firstName: field('First Name', 'firstName', { maxlength: '100', autocomplete: 'given-name' }),
      lastName: field('Last Name', 'lastName', { maxlength: '100', autocomplete: 'family-name' }),
      email: field('Email', 'email', { type: 'email', maxlength: '255', autocomplete: 'email' }),
      password: field('Password', 'password', { type: 'password', maxlength: '72', autocomplete: isReg ? 'new-password' : 'current-password' }),
    };
    const v = (id) => $('#' + id).value;
    const submit = async () => {
      err.textContent = '';
      try {
        if (isReg) await api('POST', '/auth/register', { email: v('email').trim(), password: v('password'), firstName: v('firstName').trim(), lastName: v('lastName').trim() });
        const t = await api('POST', '/auth/login', { email: v('email').trim(), password: v('password') });
        store.token = t.accessToken; await refreshUser(); renderNav(); toast('Welcome!'); location.hash = '#/';
      } catch (e) { err.textContent = e instanceof ApiError && e.status === 401 ? 'Invalid email or password' : errText(e); }
    };
    mount(h('div', { class: 'panel auth' }, h('h1', { text: isReg ? 'Create account' : 'Log in' }),
      isReg ? [els.firstName, els.lastName] : null, els.email, els.password, err,
      h('button', { class: 'btn', text: isReg ? 'Register' : 'Log in', onclick: submit }),
      h('p', { class: 'muted' }, isReg ? 'Have an account? ' : 'New here? ', h('a', { href: isReg ? '#/login' : '#/register', text: isReg ? 'Log in' : 'Register' }))));
  }

  // ---------- router ----------
  const routes = [
    [/^#?\/?$/, viewHome], [/^#\/book\/(\d+)$/, viewBook], [/^#\/cart$/, viewCart], [/^#\/checkout$/, viewCheckout],
    [/^#\/pay\/(\d+)$/, viewPay], [/^#\/confirmed\/(\d+)$/, viewConfirmed], [/^#\/orders$/, viewOrders],
    [/^#\/shipment\/(\d+)$/, viewShipment], [/^#\/wishlist$/, viewWishlist],
    [/^#\/login$/, () => authForm('login')], [/^#\/register$/, () => authForm('register')],
  ];

  async function route() {
    const hash = location.hash || '#/';
    for (const [re, fn] of routes) {
      const m = hash.match(re);
      if (m) {
        try { await fn(...m.slice(1)); }
        catch (e) { mount(h('p', { class: e instanceof ApiError && e.status === 404 ? 'empty' : 'err', text: e instanceof ApiError && e.status === 404 ? 'Not found.' : errText(e) })); }
        return;
      }
    }
    mount(h('p', { class: 'empty', text: 'Page not found.' }));
  }

  window.addEventListener('hashchange', route);
  (async () => { await refreshUser(); renderNav(); route(); })();
})();
