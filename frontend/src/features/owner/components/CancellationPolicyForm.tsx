import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../../api/apiError'
import { getCancellationPolicy, saveCancellationPolicy, type PolicyTier } from '../api/ownerCancellationPolicyApi'

export function CancellationPolicyForm({ stadiumId }: { stadiumId: number }) {
  const client = useQueryClient()
  const key = ['owner-cancellation-policy', stadiumId]
  const policy = useQuery({ queryKey: key, queryFn: () => getCancellationPolicy(stadiumId), retry: false })
  const [draft, setDraft] = useState<PolicyTier[] | null>(null)
  const [validation, setValidation] = useState('')
  const save = useMutation({
    mutationFn: (tiers: PolicyTier[]) => saveCancellationPolicy(stadiumId, tiers),
    onSuccess: (result) => { client.setQueryData(key, result); setDraft(null) },
  })
  const missing = policy.error instanceof ApiError && policy.error.code === 'CANCELLATION_POLICY_REQUIRED'
  const tiers = draft ?? policy.data?.tiers ?? []

  function change(index: number, property: keyof PolicyTier, value: string) {
    setDraft(tiers.map((tier, i) => i === index ? { ...tier, [property]: value === '' ? NaN : Number(value) } : tier))
  }

  function submit() {
    const sorted = [...tiers].sort((a, b) => a.cutoffMinutes - b.cutoffMinutes)
    if (!sorted.length || sorted[0].cutoffMinutes !== 0 || sorted.some((t, i) =>
      !Number.isSafeInteger(t.cutoffMinutes) || t.cutoffMinutes < 0
      || !Number.isFinite(t.refundPercentage) || t.refundPercentage < 0 || t.refundPercentage > 100
      || Math.abs(t.refundPercentage * 100 - Math.round(t.refundPercentage * 100)) > 1e-7
      || (i > 0 && (t.cutoffMinutes === sorted[i - 1].cutoffMinutes || t.refundPercentage < sorted[i - 1].refundPercentage)))) {
      setValidation('Cần mốc 0 phút, các mốc khác nhau; tỷ lệ 0–100% (tối đa 2 số lẻ), tăng hoặc giữ nguyên khi hủy sớm hơn.')
      return
    }
    setValidation('')
    save.mutate(sorted)
  }

  return <section className="owner-entity-panel">
    <h2>Chính sách hủy đặt sân</h2>
    <p>Áp dụng cho đơn online và offline mới. Đơn đã tạo giữ nguyên chính sách tại thời điểm đặt.</p>
    {policy.isPending ? <p>Đang tải chính sách…</p> : policy.isError && !missing
      ? <div role="alert">{policy.error.message}<button type="button" onClick={() => void policy.refetch()}>Tải lại</button></div>
      : <>
        <p>{policy.data ? `Phiên bản ${policy.data.version}` : 'Chưa có chính sách. Cần lưu chính sách trước khi tạo đơn.'}</p>
        <form onSubmit={(e) => { e.preventDefault(); submit() }}>
          <fieldset disabled={save.isPending}>
            <legend>Mốc thời gian hủy trước giờ bắt đầu (bao gồm đúng mốc)</legend>
            {tiers.map((tier, i) => <div key={i}>
              <label>Trước giờ bắt đầu (phút)
                <input aria-label={`Mốc phút ${i + 1}`} type="number" min="0" step="1" required value={Number.isNaN(tier.cutoffMinutes) ? '' : tier.cutoffMinutes} onChange={(e) => change(i, 'cutoffMinutes', e.target.value)} />
              </label>
              <label>Tỷ lệ hoàn (%)
                <input aria-label={`Tỷ lệ hoàn ${i + 1}`} type="number" min="0" max="100" step="0.01" required value={Number.isNaN(tier.refundPercentage) ? '' : tier.refundPercentage} onChange={(e) => change(i, 'refundPercentage', e.target.value)} />
              </label>
              <button type="button" onClick={() => setDraft(tiers.filter((_, index) => i !== index))}>Xóa mốc {i + 1}</button>
            </div>)}
            <button type="button" disabled={tiers.length >= 100} onClick={() => setDraft([...tiers, { cutoffMinutes: 0, refundPercentage: 0 }])}>Thêm mốc</button>
            <button type="button" onClick={() => setDraft([{ cutoffMinutes: 0, refundPercentage: 0 }, { cutoffMinutes: 1440, refundPercentage: 100 }])}>Dùng ví dụ 24 giờ hoàn 100%</button>
            <button className="button" type="submit">{save.isPending ? 'Đang lưu…' : 'Lưu phiên bản mới'}</button>
          </fieldset>
        </form>
        {validation && <p role="alert">{validation}</p>}
        {save.isError && <p role="alert">{save.error instanceof ApiError && save.error.code === 'CANCELLATION_POLICY_INVALID' ? 'Chính sách không hợp lệ. Kiểm tra các mốc và tỷ lệ hoàn.' : save.error.message}</p>}
        {save.isSuccess && <p role="status">Đã lưu phiên bản {save.data.version}.</p>}
      </>}
  </section>
}
