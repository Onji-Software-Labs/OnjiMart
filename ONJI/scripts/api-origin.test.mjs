import assert from 'node:assert/strict';
import { test } from 'node:test';
import { resolveApiBaseURL } from '../lib/api/apiOrigin.ts';

const staging = 'https://staging.example.test';

test('native global window without location uses the configured origin', () => {
  assert.equal(resolveApiBaseURL({}, staging), staging);
  assert.equal(resolveApiBaseURL(undefined, staging), staging);
  assert.equal(resolveApiBaseURL({}, undefined), undefined);
});

test('local browser prefers the current origin, including IPv6 loopback', () => {
  for (const hostname of ['localhost', '127.0.0.1', '[::1]']) {
    const origin = 'http://' + hostname + ':8088';
    assert.equal(resolveApiBaseURL({ location: { hostname, origin } }, staging), origin);
  }
});

test('hosted web prefers a configured API and otherwise uses its own origin', () => {
  const origin = 'https://app.example.test';
  const browser = { location: { hostname: 'app.example.test', origin } };
  assert.equal(resolveApiBaseURL(browser, staging), staging);
  assert.equal(resolveApiBaseURL(browser), origin);
});
