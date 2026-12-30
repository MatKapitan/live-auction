import { describe, expect, it } from 'vitest'
import { formatEuros, parseEuros } from './money'

describe('formatEuros', () => {
  it.each([
    [10_500, '€105'],
    [10_550, '€105.50'],
    [5, '€0.05'],
    [123_456_700, '€1,234,567'],
  ])('shows %i cents as %s', (cents, text) => {
    expect(formatEuros(cents)).toBe(text)
  })
})

describe('parseEuros', () => {
  it.each([
    ['105', 10_500],
    [' 105 ', 10_500],
    ['€105', 10_500],
    ['105.5', 10_550],
    ['105,50', 10_550],
    ['0.29', 29], // 0.29 * 100 is 28.999999999999996 in JavaScript
    ['1000000', 100_000_000],
  ])('reads "%s" as %i cents', (text, cents) => {
    expect(parseEuros(text)).toBe(cents)
  })

  // "1.000" could mean one euro or one thousand. Asking is better than guessing with money.
  it.each(['', 'abc', '-5', '1.000', '1,000', '1.2.3', '1e5', '10.555'])('does not guess what "%s" means', (text) => {
    expect(parseEuros(text)).toBeNull()
  })
})
