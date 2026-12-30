/** All amounts are whole cents, because 0.1 + 0.2 is not 0.3 in JavaScript. */
const wholeEuros = new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR', minimumFractionDigits: 0 })
const eurosAndCents = new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR' })

export function formatEuros(cents: number): string {
  return (cents % 100 === 0 ? wholeEuros : eurosAndCents).format(cents / 100)
}

/** Reads what a person typed. Returns null if it is not clearly an amount. */
export function parseEuros(text: string): number | null {
  const match = /^€?\s*(\d{1,9})(?:[.,](\d{1,2}))?$/.exec(text.trim())
  if (!match) return null
  const [, euros, cents = ''] = match
  return Number(euros) * 100 + Number(cents.padEnd(2, '0'))
}
