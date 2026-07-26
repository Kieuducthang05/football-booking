import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from './authApi'
import { ForgotPasswordPage } from './ForgotPasswordPage'

vi.mock('./authApi', () => ({
  forgotPassword: vi.fn(),
  resetPassword: vi.fn(),
}))

describe('ForgotPasswordPage', () => {
  beforeEach(() => {
    vi.mocked(authApi.forgotPassword).mockReset()
    vi.mocked(authApi.resetPassword).mockReset()
    vi.mocked(authApi.forgotPassword).mockResolvedValue({
      message: 'If an active account exists, a reset code has been sent',
    })
    vi.mocked(authApi.resetPassword).mockResolvedValue(undefined)
  })

  it('requests a code and resets the password with the six digit code', async () => {
    const user = userEvent.setup()

    render(
      <MemoryRouter initialEntries={['/forgot-password']}>
        <Routes>
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/login" element={<div>Login destination</div>} />
        </Routes>
      </MemoryRouter>,
    )

    await user.type(screen.getByLabelText('Email *'), 'Customer@Example.com')
    await user.click(screen.getByRole('button', { name: 'Gửi mã xác nhận' }))

    expect(authApi.forgotPassword).toHaveBeenCalledWith({
      email: 'Customer@Example.com',
    })
    expect(await screen.findByText('Nhập mã 6 số đã gửi tới customer@example.com.')).toBeInTheDocument()

    await user.type(screen.getByLabelText('Mã xác nhận *'), '123456')
    await user.type(screen.getByLabelText('Mật khẩu mới *'), 'NewStrongPass123')
    await user.type(screen.getByLabelText('Xác nhận mật khẩu mới *'), 'NewStrongPass123')
    await user.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu' }))

    expect(authApi.resetPassword).toHaveBeenCalledWith({
      email: 'customer@example.com',
      code: '123456',
      newPassword: 'NewStrongPass123',
    })
    expect(await screen.findByText('Login destination')).toBeInTheDocument()
  })
})
