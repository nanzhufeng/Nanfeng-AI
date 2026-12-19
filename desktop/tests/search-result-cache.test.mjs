import test from 'node:test';
import assert from 'node:assert/strict';
import { createSearchResultCache } from '../src/search-result-cache.mjs';
test('empty text and image tabs project the already loaded all catalog without blocking on another query', () => {
  const cache = createSearchResultCache();
  cache.set({category:'all'}, { hits: [{contentKind:'TEXT',entryId:'t'}, {contentKind:'IMAGE',entryId:'i'}, {contentKind:'FILE',entryId:'f',fileType:'pdf'}] });
  assert.deepEqual(cache.get({category:'text'}).hits.map(x=>x.entryId), ['t']);
  assert.deepEqual(cache.get({category:'image'}).hits.map(x=>x.entryId), ['i']);
  assert.equal(cache.get({category:'image',query:'new query'}), null);
  assert.equal(cache.get({category:'image',sortMode:'timeAscending'}), null);
  cache.clear();
  assert.equal(cache.get({category:'image'}), null);
});

test('cached pages are scoped to their offset, including catalog fallback', () => {
  const cache = createSearchResultCache();
  const first = { hits: [{ contentKind: 'TEXT', entryId: 'first' }], hasMore: true };
  const second = { hits: [{ contentKind: 'TEXT', entryId: 'second' }], hasMore: false };
  cache.set({ category: 'all', offset: 0 }, first);
  assert.equal(cache.get({ category: 'text', offset: 1 }), null);
  cache.set({ category: 'all', offset: 1 }, second);
  assert.deepEqual(cache.get({ category: 'all', offset: 0 }), first);
  assert.deepEqual(cache.get({ category: 'all', offset: 1 }), second);
});

test('the warm body catalog retains title hits from the all category', () => {
  const cache = createSearchResultCache();
  const hits = [{ contentKind: 'TITLE', entryId: 'title' }, { contentKind: 'TEXT', entryId: 'body' }];
  cache.set({ category: 'all' }, { hits });
  assert.deepEqual(cache.get({ category: 'text' }).hits, hits);
});
