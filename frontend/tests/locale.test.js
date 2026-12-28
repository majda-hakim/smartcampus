import test from 'node:test'
import assert from 'node:assert/strict'
import { translate } from '../src/context/localeMessages.js'

test('locale dictionaries provide Arabic navigation labels and French fallbacks', () => {
  assert.equal(translate('rooms', 'ar'), 'القاعات')
  assert.equal(translate('rooms', 'fr'), 'Salles')
  assert.equal(translate('unknown', 'ar'), 'unknown')
})
