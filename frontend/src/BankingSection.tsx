import { useEffect, useState } from 'react'
import {
  disconnectBank,
  getBankAspsps,
  getBankConnections,
  getBankTransactions,
  startBankAuthorization,
  syncBankConnection,
} from './api'
import type { BankAccount, BankAspsp, BankConnection, BankTransaction } from './types'

const dateFormatter = new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium' })
const dateTimeFormatter = new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium', timeStyle: 'short' })
const countries = [
  ['ES', 'España'],
  ['FI', 'Finlandia'],
  ['SE', 'Suecia'],
  ['DK', 'Dinamarca'],
  ['NO', 'Noruega'],
  ['NL', 'Países Bajos'],
  ['DE', 'Alemania'],
  ['FR', 'Francia'],
  ['IT', 'Italia'],
  ['PT', 'Portugal'],
]

function dateValue(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function errorText(error: unknown) {
  return error instanceof Error ? error.message : 'No se pudo completar la operación.'
}

function formatCurrency(value: string, currency: string) {
  const amount = Number(value)
  if (!Number.isFinite(amount)) return `${value} ${currency}`.trim()
  try {
    return new Intl.NumberFormat('es-ES', { style: 'currency', currency: currency || 'EUR' }).format(amount)
  } catch {
    return `${amount.toFixed(2)} ${currency || 'EUR'}`
  }
}

function syncMessage(bank: string, result: { imported: number; alreadyImported: number }) {
  if (result.imported === 0) return `${bank}: no hay movimientos nuevos.`
  const plural = result.imported === 1 ? 'movimiento nuevo' : 'movimientos nuevos'
  return `${bank}: ${result.imported} ${plural} importados a tus estadísticas.`
}

export default function BankingSection({ onSynced }: { onSynced?: () => void }) {
  const [country, setCountry] = useState('ES')
  const [aspsps, setAspsps] = useState<BankAspsp[]>([])
  const [connections, setConnections] = useState<BankConnection[]>([])
  const [selectedAccount, setSelectedAccount] = useState<{
    connection: BankConnection
    account: BankAccount
  } | null>(null)
  const [transactions, setTransactions] = useState<BankTransaction[]>([])
  const [loadingBanks, setLoadingBanks] = useState(true)
  const [loadingConnections, setLoadingConnections] = useState(true)
  const [loadingTransactions, setLoadingTransactions] = useState(false)
  const [connectingBank, setConnectingBank] = useState('')
  const [syncingId, setSyncingId] = useState('')
  const [error, setError] = useState('')
  const [bankError, setBankError] = useState('')
  const [connectionsError, setConnectionsError] = useState('')
  const [transactionsError, setTransactionsError] = useState('')
  const [notice, setNotice] = useState('')

  async function loadConnections(): Promise<BankConnection[]> {
    setLoadingConnections(true)
    setConnectionsError('')
    try {
      const loaded = await getBankConnections()
      setConnections(loaded)
      return loaded
    } catch (requestError) {
      setConnectionsError(errorText(requestError))
      return []
    } finally {
      setLoadingConnections(false)
    }
  }

  async function sync(connection: BankConnection, refresh = true) {
    setSyncingId(connection.id)
    setError('')
    try {
      const result = await syncBankConnection(connection.id)
      setNotice(syncMessage(connection.aspspName, result))
      onSynced?.()
      if (refresh) await loadConnections()
    } catch (requestError) {
      setError(`No se pudo sincronizar ${connection.aspspName}: ${errorText(requestError)}`)
    } finally {
      setSyncingId('')
    }
  }

  useEffect(() => {
    const params = new URLSearchParams(window.location.search)
    const result = params.get('banking')
    if (result === 'success') setNotice('La cuenta bancaria se ha enlazado correctamente.')
    if (result === 'cancelled') setNotice('Has cancelado el proceso de autorización bancaria.')
    if (result === 'error') setError('No se pudo completar la autorización bancaria. Inténtalo de nuevo.')
    if (result) {
      window.history.replaceState({}, '', `${window.location.pathname}${window.location.hash}`)
    }
    void loadConnections().then(async (loaded) => {
      // Tras vincular un banco, importa sus movimientos sin que el usuario tenga que pulsar nada.
      if (result !== 'success') return
      const pending = loaded.filter((connection) => connection.lastSyncedAt === null)
      for (const connection of pending) await sync(connection, false)
      if (pending.length > 0) await loadConnections()
    })
  }, [])

  useEffect(() => {
    let active = true
    setLoadingBanks(true)
    setBankError('')
    getBankAspsps(country).then((result) => {
      if (active) {
        setAspsps(result)
      }
    }).catch((requestError: unknown) => {
      if (active) setBankError(errorText(requestError))
    }).finally(() => {
      if (active) setLoadingBanks(false)
    })
    return () => { active = false }
  }, [country])

  async function connect(aspsp: BankAspsp) {
    setConnectingBank(aspsp.name)
    setError('')
    try {
      const { authorizationUrl } = await startBankAuthorization(aspsp.name, aspsp.country)
      window.location.assign(authorizationUrl)
    } catch (requestError) {
      setError(errorText(requestError))
      setConnectingBank('')
    }
  }

  async function showTransactions(connection: BankConnection, account: BankAccount) {
    setSelectedAccount({ connection, account })
    setLoadingTransactions(true)
    setError('')
    setTransactionsError('')
    const to = new Date()
    const from = new Date()
    from.setDate(from.getDate() - 30)
    try {
      setTransactions(await getBankTransactions(
        connection.id,
        account.uid,
        dateValue(from),
        dateValue(to),
      ))
    } catch (requestError) {
      setTransactionsError(errorText(requestError))
      setTransactions([])
    } finally {
      setLoadingTransactions(false)
    }
  }

  async function unlink(connection: BankConnection) {
    if (!window.confirm(`¿Quieres desconectar ${connection.aspspName}?`)) return
    setError('')
    try {
      await disconnectBank(connection.id)
      if (selectedAccount?.connection.id === connection.id) {
        setSelectedAccount(null)
        setTransactions([])
      }
      await loadConnections()
    } catch (requestError) {
      setError(errorText(requestError))
    }
  }

  return (
    <section className="banking-page">
      <div className="panel banking-intro">
        <div className="section-intro">
          <div>
            <h2>Cuentas bancarias</h2>
            <p>Conecta tu banco en modo de solo lectura para ver saldos y sumar sus movimientos a tus estadísticas.</p>
          </div>
          <span className="banking-badge">Solo lectura</span>
        </div>
        <p className="banking-privacy">
          La autorización se realiza en la página segura de tu banco. Al sincronizar guardamos los
          movimientos confirmados de los últimos 90 días y el saldo de tus cuentas para calcular tus
          estadísticas; nunca podemos mover dinero. La sesión bancaria se cifra en el servidor.
        </p>
      </div>

      {notice && <div className="banking-notice">{notice}<button onClick={() => setNotice('')}>×</button></div>}
      {error && <div className="alert banking-alert">{error}</div>}

      <section className="panel banking-panel">
        <div className="panel-heading">
          <div><h2>Enlazar una cuenta</h2><p>Elige el país y tu entidad bancaria.</p></div>
        </div>
        <label className="bank-country">
          País
          <select value={country} onChange={(event) => setCountry(event.target.value)}>
            {countries.map(([code, name]) => <option value={code} key={code}>{name}</option>)}
          </select>
        </label>
        {bankError ? <p className="banking-empty">No se pudo cargar la lista: {bankError}</p>
          : loadingBanks ? <p className="banking-empty">Cargando entidades disponibles...</p>
          : aspsps.length === 0 ? <p className="banking-empty">No se encontraron entidades para este país.</p>
            : <div className="bank-list">{aspsps.map((aspsp) => (
              <div className="bank-option" key={`${aspsp.country}-${aspsp.name}`}>
                <span className="bank-mark">€</span>
                <strong>{aspsp.name}</strong>
                <button
                  className="primary-button"
                  disabled={connectingBank !== ''}
                  onClick={() => void connect(aspsp)}
                >
                  {connectingBank === aspsp.name ? 'Conectando...' : 'Conectar'}
                </button>
              </div>
            ))}</div>}
      </section>

      <section className="panel banking-panel">
        <div className="panel-heading">
          <div><h2>Tus conexiones</h2><p>Solo tú puedes consultar estas cuentas.</p></div>
          <button className="text-button" onClick={() => void loadConnections()}>Actualizar <span>↻</span></button>
        </div>
        {connectionsError ? <p className="banking-empty">No se pudieron cargar las conexiones: {connectionsError}</p>
          : loadingConnections ? <p className="banking-empty">Cargando cuentas...</p>
          : connections.length === 0 ? <p className="banking-empty">Todavía no has enlazado ninguna cuenta.</p>
            : <div className="bank-connections">{connections.map((connection) => (
              <article className="bank-connection" key={connection.id}>
                <div className="bank-connection-heading">
                  <div><strong>{connection.aspspName}</strong><small>{connection.country} · Acceso hasta {dateFormatter.format(new Date(connection.accessValidUntil))} · {connection.lastSyncedAt ? `Sincronizado ${dateTimeFormatter.format(new Date(connection.lastSyncedAt))}` : 'Sin sincronizar'}</small></div>
                  <div className="bank-connection-actions">
                    <button className="primary-button" disabled={syncingId !== ''} onClick={() => void sync(connection)}>{syncingId === connection.id ? 'Sincronizando...' : 'Sincronizar'}</button>
                    <button className="edit-button" disabled={syncingId === connection.id} onClick={() => void unlink(connection)}>Desconectar</button>
                  </div>
                </div>
                {connection.accounts.map((account) => (
                  <div className="bank-account" key={account.uid}>
                    <div className="bank-account-title">
                      <span className="bank-mark">€</span>
                      <div><strong>{account.name}</strong><small>{account.maskedAccountId || 'Cuenta bancaria'} · {account.currency}</small></div>
                    </div>
                    <div className="bank-balances">
                      {account.balances.length === 0 ? <span>Saldo no disponible</span> : account.balances.map((balance, index) => (
                        <div key={`${balance.type}-${index}`}>
                          <small>{balance.name || 'Saldo'}</small>
                          <strong>{formatCurrency(balance.amount, balance.currency || account.currency)}</strong>
                        </div>
                      ))}
                    </div>
                    <button className="text-button" onClick={() => void showTransactions(connection, account)}>Ver movimientos <span>→</span></button>
                  </div>
                ))}
              </article>
            ))}</div>}
      </section>

      {selectedAccount && <section className="panel banking-panel">
        <div className="panel-heading">
          <div><h2>Movimientos · {selectedAccount.account.name}</h2><p>Últimos 30 días · Datos consultados directamente al banco.</p></div>
          <button className="text-button" onClick={() => setSelectedAccount(null)}>Cerrar <span>×</span></button>
        </div>
        {transactionsError ? <p className="banking-empty">No se pudieron cargar los movimientos: {transactionsError}</p>
          : loadingTransactions ? <p className="banking-empty">Consultando al banco...</p>
          : transactions.length === 0 ? <p className="banking-empty">No hay movimientos disponibles en este periodo.</p>
            : <div className="transaction-list">{transactions.map((transaction) => {
              const isIncome = transaction.direction === 'CRDT'
              const amount = Number(transaction.amount)
              return <div className="transaction-row" key={transaction.id}>
                <span className={`transaction-icon ${isIncome ? 'income' : 'expense'}`}>{isIncome ? '↗' : '↘'}</span>
                <div className="transaction-name"><strong>{transaction.description || 'Movimiento bancario'}</strong><small>{transaction.bookingDate || 'Fecha no disponible'} · {transaction.status}</small></div>
                <strong className={`amount ${isIncome ? 'income' : 'expense'}`}>{isIncome ? '+' : '-'}{formatCurrency(String(Math.abs(amount)), transaction.currency)}</strong>
              </div>
            })}</div>}
      </section>}
    </section>
  )
}
