import { useMemo, useState } from 'react'
import './App.css'

const API_URL = '/api/balance/calculate'

const emptyFlow = (index) => ({
  id: `x${index}`,
  name: `Поток ${index}`,
  from: '',
  to: '',
  measured: true,
  value: 0,
  tolerance: 0.1,
  technology: { min: 0, max: 10000 },
})

const laboratoryFlows = [
  { id: 'x1', name: 'Поток 1', from: '', to: 'node1', measured: true, value: 10.005, tolerance: 0.2, technology: { min: 0, max: 10000 } },
  { id: 'x2', name: 'Поток 2', from: 'node1', to: '', measured: true, value: 3.033, tolerance: 0.121, technology: { min: 0, max: 10000 } },
  { id: 'x3', name: 'Поток 3', from: 'node1', to: 'node2', measured: true, value: 6.831, tolerance: 0.683, technology: { min: 0, max: 10000 } },
  { id: 'x4', name: 'Поток 4', from: 'node2', to: '', measured: true, value: 1.985, tolerance: 0.04, technology: { min: 0, max: 10000 } },
  { id: 'x5', name: 'Поток 5', from: 'node2', to: 'node3', measured: true, value: 5.093, tolerance: 0.102, technology: { min: 0, max: 10000 } },
  { id: 'x6', name: 'Поток 6', from: 'node3', to: '', measured: true, value: 4.057, tolerance: 0.081, technology: { min: 0, max: 10000 } },
  { id: 'x7', name: 'Поток 7', from: 'node3', to: '', measured: true, value: 0.991, tolerance: 0.02, technology: { min: 0, max: 10000 } },
]

const laboratoryNodes = [
  { id: 'node1', expectedBalance: 0 },
  { id: 'node2', expectedBalance: 0 },
  { id: 'node3', expectedBalance: 0 },
]

const relationTemplate = (index) => ({
  id: `relation-${index}`,
  description: '',
  terms: [
    { flowId: 'x1', coefficient: 1 },
    { flowId: 'x2', coefficient: -1 },
  ],
  equals: 0,
})

function App() {
  const [flows, setFlows] = useState(laboratoryFlows)
  const [nodes, setNodes] = useState(laboratoryNodes)
  const [relations, setRelations] = useState([])
  const [activePreset, setActivePreset] = useState('test1Original')
  const [apiUrl, setApiUrl] = useState(API_URL)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(false)

  const requestBody = useMemo(
    () => ({
      flows: flows.map((flow) => ({
        id: flow.id.trim(),
        name: flow.name.trim() || null,
        from: flow.from.trim() || null,
        to: flow.to.trim() || null,
        measured: flow.measured,
        value: flow.measured ? numberOrZero(flow.value) : null,
        tolerance: flow.measured ? numberOrZero(flow.tolerance) : null,
        technology: {
          min: numberOrZero(flow.technology.min),
          max: numberOrZero(flow.technology.max),
        },
      })),
      nodes: nodes.map((node) => ({
        id: node.id.trim(),
        expectedBalance: numberOrZero(node.expectedBalance),
      })),
      relations: relations.map((relation) => ({
        id: relation.id.trim(),
        description: relation.description.trim() || null,
        terms: relation.terms.map((term) => ({
          flowId: term.flowId,
          coefficient: numberOrZero(term.coefficient),
        })),
        equals: numberOrZero(relation.equals),
      })),
    }),
    [flows, nodes, relations],
  )

  const validationErrors = useMemo(() => validate(flows, nodes, relations), [flows, nodes, relations])

  async function calculateBalance() {
    setError('')
    setResult(null)

    if (validationErrors.length > 0) {
      setError(validationErrors[0])
      return
    }

    setIsLoading(true)
    try {
      const response = await fetch(apiUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(requestBody),
      })
      const payload = await response.json()
      if (!response.ok) {
        throw new Error(payload.message || 'Сервер вернул ошибку')
      }
      setResult(payload)
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Не удалось выполнить расчет')
    } finally {
      setIsLoading(false)
    }
  }

  function loadOriginalExample() {
    setFlows(laboratoryFlows)
    setNodes(laboratoryNodes)
    setRelations([])
    setActivePreset('test1Original')
    setResult(null)
    setError('')
  }

  function loadEightFlowExample() {
    setFlows([
      ...laboratoryFlows,
      { id: 'x8', name: 'Поток 8', from: 'node1', to: '', measured: true, value: 6.666, tolerance: 0.667, technology: { min: 0, max: 10000 } },
    ])
    setNodes(laboratoryNodes)
    setRelations([])
    setActivePreset('test2V1')
    setResult(null)
    setError('')
  }

  function loadRelationExample() {
    setFlows([
      ...laboratoryFlows,
      { id: 'x8', name: 'Поток 8', from: 'node1', to: '', measured: true, value: 6.666, tolerance: 0.667, technology: { min: 0, max: 10000 } },
    ])
    setNodes(laboratoryNodes)
    setRelations([
      {
        id: 'x1-equals-10-x2',
        description: 'Поток x1 должен быть в 10 раз больше потока x2',
        terms: [
          { flowId: 'x1', coefficient: 1 },
          { flowId: 'x2', coefficient: -10 },
        ],
        equals: 0,
      },
    ])
    setActivePreset('test3V1Modified')
    setResult(null)
    setError('')
  }

  return (
    <main className="app-shell">
      <header className="topbar">
        <div>
          <h1>Балансировка потоков</h1>
          <p>Клиент для расчета баланса с учетом sigma и технологических ограничений</p>
        </div>
        <div className="server-control">
          <label htmlFor="apiUrl">API</label>
          <input id="apiUrl" value={apiUrl} onChange={(event) => setApiUrl(event.target.value)} />
        </div>
      </header>

      <section className="toolbar" aria-label="Шаблоны">
        <div className="preset-group" aria-label="Пресеты из исходного Kotlin-файла">
          <button type="button" className={activePreset === 'test1Original' ? 'active' : ''} onClick={loadOriginalExample}>test1Original</button>
          <button type="button" className={activePreset === 'test2V1' ? 'active' : ''} onClick={loadEightFlowExample}>test2V1</button>
          <button type="button" className={activePreset === 'test3V1Modified' ? 'active' : ''} onClick={loadRelationExample}>test3V1Modified</button>
        </div>
        <button type="button" onClick={() => setFlows((items) => [...items, emptyFlow(items.length + 1)])}>+ поток</button>
        <button type="button" onClick={() => setNodes((items) => [...items, { id: `node${items.length + 1}`, expectedBalance: 0 }])}>+ узел</button>
        <button type="button" onClick={() => setRelations((items) => [...items, relationTemplate(items.length + 1)])}>+ связь</button>
      </section>

      <div className="workspace">
        <section className="editor-column">
          <Panel title="Потоки" meta={`${flows.length} шт.`}>
            <div className="flow-list">
              {flows.map((flow, index) => (
                <FlowRow
                  key={flow.id || index}
                  flow={flow}
                  nodes={nodes}
                  onChange={(next) => updateItem(setFlows, index, next)}
                  onRemove={() => removeItem(setFlows, index)}
                />
              ))}
            </div>
          </Panel>

          <Panel title="Узлы" meta={`${nodes.length} шт.`}>
            <div className="node-grid">
              {nodes.map((node, index) => (
                <div className="node-row" key={node.id || index}>
                  <label>
                    ID
                    <input value={node.id} onChange={(event) => updateItem(setNodes, index, { ...node, id: event.target.value })} />
                  </label>
                  <label>
                    Ожидаемый баланс
                    <input type="number" value={node.expectedBalance} onChange={(event) => updateItem(setNodes, index, { ...node, expectedBalance: event.target.value })} />
                  </label>
                  <button type="button" className="icon-button danger" onClick={() => removeItem(setNodes, index)} aria-label="Удалить узел">×</button>
                </div>
              ))}
            </div>
          </Panel>

          <Panel title="Связи" meta={`${relations.length} шт.`}>
            {relations.length === 0 ? (
              <EmptyState text="Дополнительные связи не заданы" />
            ) : (
              <div className="relation-list">
                {relations.map((relation, index) => (
                  <RelationRow
                    key={relation.id || index}
                    relation={relation}
                    flows={flows}
                    onChange={(next) => updateItem(setRelations, index, next)}
                    onRemove={() => removeItem(setRelations, index)}
                  />
                ))}
              </div>
            )}
          </Panel>
        </section>

        <aside className="result-column">
          <section className="run-panel">
            <div>
              <h2>Расчет</h2>
              <p>{validationErrors.length === 0 ? 'Данные готовы к отправке' : validationErrors[0]}</p>
            </div>
            <button type="button" className="primary-action" disabled={isLoading} onClick={calculateBalance}>
              {isLoading ? 'Расчет...' : 'Рассчитать'}
            </button>
          </section>

          {error && <div className="notice error">{error}</div>}
          {result && <ResultView result={result} />}

          <Panel title="JSON запроса" meta="preview">
            <pre className="json-preview">{JSON.stringify(requestBody, null, 2)}</pre>
          </Panel>
        </aside>
      </div>
    </main>
  )
}

function Panel({ title, meta, children }) {
  return (
    <section className="panel">
      <div className="panel-heading">
        <h2>{title}</h2>
        <span>{meta}</span>
      </div>
      {children}
    </section>
  )
}

function FlowRow({ flow, nodes, onChange, onRemove }) {
  return (
    <article className="flow-row">
      <div className="row-head">
        <label>
          ID
          <input value={flow.id} onChange={(event) => onChange({ ...flow, id: event.target.value })} />
        </label>
        <label>
          Название
          <input value={flow.name} onChange={(event) => onChange({ ...flow, name: event.target.value })} />
        </label>
        <label className="switch">
          <input
            type="checkbox"
            checked={flow.measured}
            onChange={(event) => onChange({ ...flow, measured: event.target.checked })}
          />
          Измеряемый
        </label>
        <button type="button" className="icon-button danger" onClick={onRemove} aria-label="Удалить поток">×</button>
      </div>

      <div className="flow-grid">
        <label>
          Из узла
          <NodeSelect value={flow.from} nodes={nodes} onChange={(value) => onChange({ ...flow, from: value })} />
        </label>
        <label>
          В узел
          <NodeSelect value={flow.to} nodes={nodes} onChange={(value) => onChange({ ...flow, to: value })} />
        </label>
        <label>
          Значение
          <input type="number" disabled={!flow.measured} value={flow.value} onChange={(event) => onChange({ ...flow, value: event.target.value })} />
        </label>
        <label>
          Sigma / погрешность
          <input type="number" disabled={!flow.measured} value={flow.tolerance} onChange={(event) => onChange({ ...flow, tolerance: event.target.value })} />
        </label>
        <label>
          Тех. минимум
          <input type="number" value={flow.technology.min} onChange={(event) => onChange({ ...flow, technology: { ...flow.technology, min: event.target.value } })} />
        </label>
        <label>
          Тех. максимум
          <input type="number" value={flow.technology.max} onChange={(event) => onChange({ ...flow, technology: { ...flow.technology, max: event.target.value } })} />
        </label>
      </div>
    </article>
  )
}

function NodeSelect({ value, nodes, onChange }) {
  return (
    <select value={value} onChange={(event) => onChange(event.target.value)}>
      <option value="">Внешняя граница</option>
      {nodes.map((node) => (
        <option key={node.id} value={node.id}>{node.id}</option>
      ))}
    </select>
  )
}

function RelationRow({ relation, flows, onChange, onRemove }) {
  return (
    <article className="relation-row">
      <div className="row-head">
        <label>
          ID
          <input value={relation.id} onChange={(event) => onChange({ ...relation, id: event.target.value })} />
        </label>
        <label>
          Описание
          <input value={relation.description} onChange={(event) => onChange({ ...relation, description: event.target.value })} />
        </label>
        <label>
          Правая часть
          <input type="number" value={relation.equals} onChange={(event) => onChange({ ...relation, equals: event.target.value })} />
        </label>
        <button type="button" className="icon-button danger" onClick={onRemove} aria-label="Удалить связь">×</button>
      </div>

      <div className="terms">
        {relation.terms.map((term, index) => (
          <div className="term-row" key={`${term.flowId}-${index}`}>
            <label>
              Коэф.
              <input
                type="number"
                value={term.coefficient}
                onChange={(event) => updateTerm(relation, index, { ...term, coefficient: event.target.value }, onChange)}
              />
            </label>
            <label>
              Поток
              <select value={term.flowId} onChange={(event) => updateTerm(relation, index, { ...term, flowId: event.target.value }, onChange)}>
                {flows.map((flow) => (
                  <option key={flow.id} value={flow.id}>{flow.id}</option>
                ))}
              </select>
            </label>
            <button type="button" className="icon-button" onClick={() => onChange({ ...relation, terms: relation.terms.filter((_, itemIndex) => itemIndex !== index) })} aria-label="Удалить член">−</button>
          </div>
        ))}
        <button
          type="button"
          className="secondary-action"
          onClick={() => onChange({ ...relation, terms: [...relation.terms, { flowId: flows[0]?.id || '', coefficient: 1 }] })}
        >
          + член связи
        </button>
      </div>
    </article>
  )
}

function ResultView({ result }) {
  const isBalanced = result.status === 'BALANCED'

  return (
    <section className={`result-panel ${isBalanced ? 'ok' : 'bad'}`}>
      <div className="result-status">
        <strong>{isBalanced ? 'Баланс найден' : 'Баланс не найден'}</strong>
        <span>{result.message}</span>
      </div>

      {result.flows?.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Поток</th>
                <th>Было</th>
                <th>Стало</th>
                <th>Поправка</th>
              </tr>
            </thead>
            <tbody>
              {result.flows.map((flow) => (
                <tr key={flow.id}>
                  <td>{flow.name || flow.id}</td>
                  <td>{formatValue(flow.initialValue)}</td>
                  <td>{formatValue(flow.balancedValue)}</td>
                  <td>{formatValue(flow.correction)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {result.nodes?.length > 0 && (
        <div className="compact-results">
          {result.nodes.map((node) => (
            <div key={node.id}>
              <span>{node.id}</span>
              <strong>{formatValue(node.residual)}</strong>
            </div>
          ))}
        </div>
      )}
    </section>
  )
}

function EmptyState({ text }) {
  return <div className="empty-state">{text}</div>
}

function updateItem(setter, index, value) {
  setter((items) => items.map((item, itemIndex) => (itemIndex === index ? value : item)))
}

function removeItem(setter, index) {
  setter((items) => items.filter((_, itemIndex) => itemIndex !== index))
}

function updateTerm(relation, index, term, onChange) {
  onChange({
    ...relation,
    terms: relation.terms.map((item, itemIndex) => (itemIndex === index ? term : item)),
  })
}

function numberOrZero(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatValue(value) {
  if (value === null || value === undefined) return '—'
  return Number(value).toFixed(4)
}

function validate(flows, nodes, relations) {
  const errors = []
  const flowIds = new Set()
  const nodeIds = new Set(nodes.map((node) => node.id.trim()).filter(Boolean))

  if (flows.length === 0) errors.push('Добавьте хотя бы один поток')
  if (nodes.length === 0) errors.push('Добавьте хотя бы один узел')

  flows.forEach((flow) => {
    const id = flow.id.trim()
    if (!id) errors.push('У потока должен быть ID')
    if (flowIds.has(id)) errors.push(`ID потока ${id} повторяется`)
    flowIds.add(id)
    if (flow.from && !nodeIds.has(flow.from)) errors.push(`Поток ${id} ссылается на неизвестный узел ${flow.from}`)
    if (flow.to && !nodeIds.has(flow.to)) errors.push(`Поток ${id} ссылается на неизвестный узел ${flow.to}`)
    if (flow.measured && numberOrZero(flow.tolerance) < 0) errors.push(`Погрешность потока ${id} не может быть отрицательной`)
    if (numberOrZero(flow.technology.min) > numberOrZero(flow.technology.max)) errors.push(`Технологический минимум потока ${id} больше максимума`)
  })

  relations.forEach((relation) => {
    if (!relation.id.trim()) errors.push('У связи должен быть ID')
    if (relation.terms.length === 0) errors.push(`Связь ${relation.id} должна иметь хотя бы один член`)
    relation.terms.forEach((term) => {
      if (!flowIds.has(term.flowId)) errors.push(`Связь ${relation.id} ссылается на неизвестный поток ${term.flowId}`)
    })
  })

  return errors
}

export default App
