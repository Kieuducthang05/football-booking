import type { Key, ReactNode } from 'react'

export interface DataTableColumn<TItem> {
  key: string
  header: ReactNode
  render: (item: TItem) => ReactNode
  className?: string
}

interface DataTableProps<TItem> {
  columns: DataTableColumn<TItem>[]
  items: TItem[]
  getRowKey: (item: TItem) => Key
  caption: string
}

export function DataTable<TItem>({
  columns,
  items,
  getRowKey,
  caption,
}: DataTableProps<TItem>) {
  return (
    <div className="data-table-wrap">
      <table className="data-table">
        <caption>{caption}</caption>
        <thead>
          <tr>
            {columns.map((column) => (
              <th className={column.className} key={column.key} scope="col">
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={getRowKey(item)}>
              {columns.map((column) => (
                <td className={column.className} key={column.key}>
                  {column.render(item)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
