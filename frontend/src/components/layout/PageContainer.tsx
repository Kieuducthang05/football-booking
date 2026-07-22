import type { HTMLAttributes, PropsWithChildren } from 'react'
import clsx from 'clsx'

export function PageContainer({ children, className, ...props }: PropsWithChildren<HTMLAttributes<HTMLDivElement>>) {
  return <div className={clsx('page-container', className)} {...props}>{children}</div>
}
