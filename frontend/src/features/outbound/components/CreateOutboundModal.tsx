import React, { useEffect, useState } from 'react';
import { X, Plus, Trash2, PackageCheck, Building2, AlertTriangle, RotateCcw, Sparkles } from 'lucide-react';
import { OutboundOrder, OutboundStock } from '../types';
import { outboundService, cleanOutboundText } from '../services/outboundService';
import { inventoryService } from '../../inventory/services/inventoryService';
import { SupplierItem } from '../../products/types';
import { WarehouseItem } from '../../masterdata/types';
import { warehouseService } from '../../masterdata/services/warehouseService';
import { GeminiAssistantContext } from '../../smartquery/components/GeminiAssistantDrawer';

interface Props {
    initialWarehouseId?: string | number;
    onClose: () => void;
    onCreateOrder: (order: OutboundOrder) => Promise<void>;
    onOpenGeminiAssistant?: (ctx: GeminiAssistantContext) => void;
}

export const CreateOutboundModal: React.FC<Props> = ({ initialWarehouseId, onClose, onCreateOrder, onOpenGeminiAssistant }) => {
    const [orderType, setOrderType] = useState<'SO' | 'RTV'>('SO');
    const [warehouses, setWarehouses] = useState<WarehouseItem[]>([]);
    const [warehouseId, setWarehouseId] = useState<number>(() => {
        if (initialWarehouseId && initialWarehouseId !== 'ALL') {
            const m = String(initialWarehouseId).match(/\d+/);
            if (m) return parseInt(m[0], 10);
        }
        return 1;
    });

    const [stock, setStock] = useState<OutboundStock[]>([]);
    const [partners, setPartners] = useState<Pick<SupplierItem, 'id' | 'code' | 'name'>[]>([]);
    const [partnerId, setPartnerId] = useState('');
    const [customerInput, setCustomerInput] = useState('');
    const partnerLabel = (p: Pick<SupplierItem, 'id' | 'code' | 'name'>) => `${cleanOutboundText(p.name)} (${p.code})`;
    const [carrier, setCarrier] = useState('');
    const [vehiclePlate, setVehiclePlate] = useState('');
    const [notes, setNotes] = useState('');
    const [requiredDate, setRequiredDate] = useState(() => {
        const d = new Date();
        d.setDate(d.getDate() + 2);
        return `${d.toISOString().split('T')[0]} 18:00`;
    });
    const [items, setItems] = useState<Array<{ productId: number | null; qty: number }>>([]);
    const [loading, setLoading] = useState(true);
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState('');

    useEffect(() => {
        warehouseService.getWarehouses().then((whs) => {
            if (whs && whs.length > 0) {
                setWarehouses(whs);
                setWarehouseId((prev) => {
                    if (initialWarehouseId && initialWarehouseId !== 'ALL') {
                        const matched = whs.find(
                            (w) => w.code === String(initialWarehouseId) || String(w.id) === String(initialWarehouseId)
                        );
                        if (matched) return Number(matched.id);
                    }
                    return whs.some((w) => Number(w.id) === prev) ? prev : Number(whs[0].id);
                });
            }
        });
    }, []);

    useEffect(() => {
        let active = true;
        setLoading(true);
        setError('');
        Promise.all([
            inventoryService.getClosingBalances(warehouseId, true),
            outboundService.getWarehousePartners(warehouseId),
        ])
            .then(([data, recipients]) => {
                if (!active) return;
                setStock(data);
                setPartners(recipients);
                const hasCustomerPartner = recipients.some(item => item.code?.startsWith('CUST-'));
                const suitable = recipients.filter(p => {
                    if (orderType === 'RTV') return !p.code?.startsWith('CUST-');
                    return hasCustomerPartner ? (p.code?.startsWith('CUST-') || !p.code?.startsWith('SUP-')) : true;
                });
                const defaultPartner = suitable[0] ?? recipients[0];
                if (defaultPartner) {
                    setPartnerId(defaultPartner.id);
                    if (orderType === 'SO') {
                        setCustomerInput((prev) => prev || partnerLabel(defaultPartner));
                    }
                } else {
                    setPartnerId('');
                }
            })
            .catch(() => {
                if (!active) return;
                setError('Không tải được tồn kho hoặc đối tác cho kho đã chọn.');
            })
            .finally(() => { if (active) setLoading(false); });
        return () => { active = false; };
    }, [warehouseId]);

    const hasCust = partners.some(item => item.code?.startsWith('CUST-'));
    const filteredPartners = partners.filter(p => {
        if (orderType === 'RTV') {
            return !p.code?.startsWith('CUST-');
        }
        return hasCust ? (p.code?.startsWith('CUST-') || !p.code?.startsWith('SUP-')) : true;
    });

    const matchedSoPartner = orderType === 'SO'
        ? filteredPartners.find(p => partnerLabel(p) === customerInput.trim() || cleanOutboundText(p.name) === customerInput.trim())
        : undefined;
    const activePartner = orderType === 'SO' ? matchedSoPartner : partners.find(p => p.id === partnerId);
    const isExternal = orderType === 'SO' && !activePartner;
    const receiverName = orderType === 'SO'
        ? (activePartner ? cleanOutboundText(activePartner.name) : customerInput.trim())
        : (activePartner ? cleanOutboundText(activePartner.name) : '');
    const validReceiver = orderType === 'SO'
        ? (receiverName.length >= 2 && receiverName.length <= 100)
        : Boolean(activePartner);

const getMaxQtyForOrder = (p?: OutboundStock) =>
    !p ? 0 : (orderType === 'RTV' ? (p.rtvEligibleQty ?? 0) : p.availableQty);

const products = stock.filter(p => p.warehouseId === warehouseId && getMaxQtyForOrder(p) > 0);
const valid = items.length > 0 && items.every(i => i.productId !== null && Number.isInteger(i.qty) && i.qty > 0
    && i.qty <= getMaxQtyForOrder(products.find(p => p.productId === i.productId)));
const inputClass = 'w-full rounded-xl border border-slate-300 bg-white p-2.5 text-xs text-slate-900 font-medium focus:outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-100';

const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!valid || loading || saving || !validReceiver) return;
    setSaving(true);
    setError('');
    try {
        const activeWhObj = warehouses.find(w => Number(w.id) === warehouseId || w.code === `WH${String(warehouseId).padStart(2, '0')}`);
        const whCodePrefix = activeWhObj?.code || `WH${String(warehouseId).padStart(2, '0')}`;
        const year = new Date().getFullYear();
        const prefix = orderType === 'RTV'
            ? `RTV-${whCodePrefix}-${year}`
            : `SO-${whCodePrefix}-${year}`;
        const soCode = `${prefix}-${Math.floor(100000 + Math.random() * 900000)}`;

        const baseNote = notes || (orderType === 'RTV' ? 'Xuất trả hàng lỗi QC / bao bì móp méo theo biên bản tiếp nhận đơn PO' : '');
        const transportParts: string[] = [];
        if (carrier) transportParts.push(`Vận chuyển: ${carrier}`);
        if (vehiclePlate.trim()) transportParts.push(`Biển số: ${vehiclePlate.trim()}`);
        const transportPrefix = transportParts.length > 0 ? `[${transportParts.join(' | ')}] ` : '';
        const fullNotes = `${transportPrefix}${baseNote}`.trim();

        await onCreateOrder({
            id: '',
            soCode,
            warehouseId,
            customerName: receiverName,
            partnerId: isExternal ? undefined : Number(activePartner!.id),
            shippingAddress: orderType === 'RTV' ? 'Nhà máy / Kho trả hàng của Nhà cung cấp' : 'Địa chỉ giao hàng theo hợp đồng khách hàng',
            orderDate: new Date().toLocaleString('vi-VN'),
            requiredDate,
            priority: 'NORMAL',
            status: 'PENDING',
            dispatchCarrier: carrier,
            notes: fullNotes,
            items: items.map((i, index) => {
                const p = products.find(p => p.productId === i.productId)!;
                return {
                    id: String(index + 1),
                    productId: p.productId,
                    sku: p.sku,
                    productName: p.name,
                    requestedQty: i.qty,
                    allocatedQty: 0,
                    pickedQty: 0,
                    unit: p.unit,
                    allocations: [],
                };
            }),
        });
        onClose();
    } catch (err: any) {
        setError(err.response?.data?.message || err.message || 'Không tạo được đơn xuất kho.');
        try { setStock(await inventoryService.getClosingBalances(warehouseId, true)); } catch { /* Retry */ }
    } finally { setSaving(false); }
};

return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 p-4 backdrop-blur-sm animate-in fade-in duration-200">
        <div role="dialog" aria-modal="true" aria-labelledby="outbound-title" className="max-h-[92vh] w-full max-w-4xl overflow-y-auto rounded-3xl bg-white text-slate-900 shadow-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-200 p-5 bg-slate-50">
                <div className="flex items-center gap-3">
                    <div className={`w-10 h-10 rounded-2xl flex items-center justify-center border ${orderType === 'RTV'
                        ? 'bg-purple-50 text-purple-600 border-purple-200'
                        : 'bg-blue-50 text-blue-600 border-blue-200'
                        }`}>
                        {orderType === 'RTV' ? <RotateCcw className="h-5 w-5" /> : <PackageCheck className="h-5 w-5" />}
                    </div>
                    <div>
                        <h3 id="outbound-title" className="font-bold text-base text-slate-900">
                            {orderType === 'RTV' ? 'Tạo Phiếu Xuất Trả Nhà Cung Cấp (RTV)' : 'Tạo Đơn Đặt Hàng Xuất Kho (SO)'}
                        </h3>
                    </div>
                </div>
                <button type="button" disabled={saving} onClick={onClose} aria-label="Đóng" className="p-1 rounded-lg text-slate-400 hover:text-slate-700 cursor-pointer">
                    <X className="w-5 h-5" />
                </button>
            </div>

            <form onSubmit={submit} className="space-y-4 p-6 text-sm">
                {error && (
                    <div role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700 border border-rose-200 space-y-2">
                        <div className="flex items-start gap-2">
                            <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
                            <span className="leading-relaxed font-medium">{error}</span>
                        </div>
                        {onOpenGeminiAssistant && /tồn|khả dụng|không đủ|vượt|thiếu|insufficient|stock/i.test(error) && (
                            <div className="pl-6">
                                <button
                                    type="button"
                                    onClick={() => {
                                        const whObj = warehouses.find(
                                            (w) =>
                                                Number(String(w.id).replace(/\D/g, '')) === warehouseId ||
                                                w.code === `WH0${warehouseId}` ||
                                                w.code === `WH${warehouseId}`
                                        );
                                        const whCode =
                                            whObj?.code ||
                                            (warehouseId < 10 ? `WH0${warehouseId}` : `WH${warehouseId}`);
                                        const offending =
                                            items.find((it) => {
                                                if (!it.productId) return false;
                                                const st = stock.find((s) => s.productId === it.productId);
                                                return st ? it.qty > st.availableQty : true;
                                            }) || items.find((it) => it.productId != null);
                                        const matchedStock = offending?.productId
                                            ? stock.find((s) => s.productId === offending.productId)
                                            : undefined;
                                        onOpenGeminiAssistant({
                                            title: `Kora AI — Giải Thích Thiếu Tồn (${matchedStock?.sku || whCode})`,
                                            warehouseCode: whCode,
                                            sku: matchedStock?.sku,
                                            productName: matchedStock?.name,
                                            requestedQty: offending?.qty,
                                        });
                                    }}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold shadow-xs cursor-pointer transition-colors"
                                >
                                    <Sparkles className="w-3.5 h-3.5" />
                                    <span>Phân tích nguyên nhân bằng Kora AI</span>
                                </button>
                            </div>
                        )}
                    </div>
                )}

                {/* Loại Đơn Xuất Kho (SO vs RTV) */}
                <div className="flex p-1 bg-slate-100 rounded-xl gap-1 border border-slate-200">
                    <button
                        type="button"
                        onClick={() => {
                            setOrderType('SO');
                            setItems([]);
                            if (notes === 'Xuất trả hàng lỗi QC theo biên bản tiếp nhận') setNotes('');
                            const firstCust = partners.find(p => p.code?.startsWith('CUST-')) || partners[0];
                            if (firstCust) {
                                setPartnerId(firstCust.id);
                                setCustomerInput(partnerLabel(firstCust));
                            }
                        }}
                        className={`flex-1 py-2 px-3 rounded-lg text-xs font-bold transition-all flex items-center justify-center gap-1.5 cursor-pointer ${orderType === 'SO'
                            ? 'bg-white text-blue-700 shadow-xs border border-slate-200/80'
                            : 'text-slate-600 hover:text-slate-900'
                            }`}
                    >
                        <PackageCheck className="w-3.5 h-3.5" />
                        <span>Xuất Bán Hàng (SO)</span>
                    </button>
                    <button
                        type="button"
                        onClick={() => {
                            setOrderType('RTV');
                            setItems([]);
                            const firstSup = partners.find(p => !p.code?.startsWith('CUST-'));
                            if (firstSup) setPartnerId(firstSup.id);
                            if (!notes) setNotes('Xuất trả hàng lỗi QC theo biên bản tiếp nhận');
                        }}
                        className={`flex-1 py-2 px-3 rounded-lg text-xs font-bold transition-all flex items-center justify-center gap-1.5 cursor-pointer ${orderType === 'RTV'
                            ? 'bg-purple-600 text-white shadow-xs'
                            : 'text-slate-600 hover:text-slate-900'
                            }`}
                    >
                        <RotateCcw className="w-3.5 h-3.5" />
                        <span>Xuất Trả Nhà Cung Cấp (RTV)</span>
                    </button>
                </div>

                {orderType === 'RTV' && (
                    <div className="p-3 rounded-xl bg-purple-50/80 border border-purple-200 text-purple-900 text-xs flex items-center justify-between">
                        <div className="flex items-center gap-2">
                            <span className="font-bold">Nguồn xuất hàng:</span>
                            <span className="px-2 py-0.5 rounded bg-purple-100 text-purple-800 font-bold text-[11px] border border-purple-300 font-mono">
                                Khu Biệt Trữ / Cách Ly Kiểm Định
                            </span>
                        </div>
                        <span className="text-[11px] text-purple-700 italic">Xuất trừ hàng lỗi & giải phóng góc kho cách ly</span>
                    </div>
                )}

                <div className="grid gap-4 sm:grid-cols-2">
                    <div>
                        <label className="space-y-1 text-xs font-bold text-slate-700 block mb-1">
                            Kho Xuất Hàng:
                        </label>
                        <select
                            aria-label="Kho xuất hàng"
                            className={inputClass}
                            value={warehouseId}
                            onChange={e => {
                                setWarehouseId(Number(e.target.value));
                                setPartnerId('');
                                setCustomerInput('');
                                setPartners([]);
                                setStock([]);
                                setItems([]);
                            }}
                            disabled={loading || saving}
                        >
                            {warehouses.map(w => (
                                <option key={w.id} value={w.id}>
                                    {w.name} ({w.code})
                                </option>
                            ))}
                        </select>
                    </div>

                    <div>
                        <label className="space-y-1 text-xs font-bold text-slate-700 block mb-1">
                            {orderType === 'RTV' ? 'Nhà Cung Cấp Nhận Hàng Trả (Vendor):' : 'Khách Hàng / Đối Tác Nhận:'}
                        </label>
                        {orderType === 'SO' ? <>
                            <input aria-label="Khách hàng / Đơn vị nhận" className={inputClass}
                                list="outbound-customer-suggestions" autoComplete="off"
                                value={customerInput} onChange={e => setCustomerInput(e.target.value)}
                                placeholder="Chọn khách hàng có sẵn hoặc nhập tên khách hàng mới"
                                required minLength={2} disabled={loading || saving} />
                            <datalist id="outbound-customer-suggestions">
                                {filteredPartners.map(p => <option key={p.id} value={partnerLabel(p)} />)}
                            </datalist>
                        </> : <>
                            <select
                                aria-label="Khách hàng / Đơn vị nhận"
                                className={inputClass}
                                value={partnerId}
                                onChange={e => setPartnerId(e.target.value)}
                                required
                                disabled={loading || saving}
                            >
                                <option value="" disabled>
                                    {orderType === 'RTV'
                                        ? 'Chọn nhà cung cấp tiếp nhận hàng trả'
                                        : 'Chọn khách hàng / đơn vị nhận'}
                                </option>
                                {filteredPartners.map(p => {
                                    const isCust = p.code?.startsWith('CUST-');
                                    return (
                                        <option key={p.id} value={p.id}>
                                            {isCust ? '🏢 [Khách Hàng] ' : '🏭 [Nhà Cung Cấp] '}{cleanOutboundText(p.name)} ({p.code})
                                        </option>
                                    );
                                })}
                            </select>
                        </>}
                        <p className="mt-1 text-xs text-slate-500">
                            {orderType === 'SO' ? 'Chọn từ gợi ý hoặc nhập tên khách hàng ngoài danh mục (2–100 ký tự).'
                                : 'Danh sách lấy từ các đối tác đang hoạt động trong mục Nhà cung cấp / Khách hàng.'}
                        </p>
                    </div>
                </div>

                <div className="grid gap-4 sm:grid-cols-2">
                    <div>
                        <label className="space-y-1 text-xs font-bold text-slate-700 block mb-1">
                            Thời Hạn Giao Hàng Dự Kiến:
                        </label>
                        <input
                            type="text"
                            value={requiredDate}
                            onChange={e => setRequiredDate(e.target.value)}
                            className={inputClass}
                            placeholder="YYYY-MM-DD HH:mm"
                            required
                        />
                    </div>
                    <div>
                        <label className="space-y-1 text-xs font-bold text-slate-700 block mb-1">
                            Đơn Vị Vận Chuyển:
                        </label>
                        <select
                            className={inputClass}
                            value={carrier}
                            onChange={e => setCarrier(e.target.value)}
                        >
                            <option value="">-- Chọn đơn vị vận chuyển --</option>
                            <option value="Đội xe nội bộ">Đội xe nội bộ</option>
                            <option value="Viettel Post Logistics">Viettel Post Logistics</option>
                            <option value="Giao Hàng Tiết Kiệm (GHTK)">Giao Hàng Tiết Kiệm (GHTK)</option>
                            <option value="J&T Express Logistics">J&T Express Logistics</option>
                            <option value="Khách hàng tự điều xe lấy">Khách hàng tự điều xe lấy</option>
                        </select>
                    </div>
                </div>

                <div className="grid gap-4 sm:grid-cols-2">
                    <div>
                        <label className="space-y-1 text-xs font-bold text-slate-700 block mb-1">
                            Biển Số Xe / Lái Xe Bàn Giao:
                        </label>
                        <input
                            type="text"
                            value={vehiclePlate}
                            onChange={e => setVehiclePlate(e.target.value)}
                            className={inputClass}
                            placeholder="VD: Biển số xe - Tên tài xế"
                        />
                    </div>
                    <div>
                        <label className="space-y-1 text-xs font-bold text-slate-700 block mb-1">
                            Ghi Chú Vận Hành:
                        </label>
                        <input
                            type="text"
                            value={notes}
                            onChange={e => setNotes(e.target.value)}
                            className={inputClass}
                            placeholder="Ghi chú đơn hàng (nếu có)..."
                        />
                    </div>
                </div>

                <div className="space-y-2 pt-2">
                    <div className="flex items-center justify-between">
                        <label className="text-xs font-bold text-slate-700">
                            Danh Sách Sản Phẩm Xuất ({items.length}):
                        </label>
                        <button
                            type="button"
                            className="flex items-center gap-1 text-xs font-bold text-blue-600 hover:text-blue-800 disabled:opacity-40 cursor-pointer"
                            disabled={loading || saving || items.length >= products.length}
                            onClick={() => setItems(prev => [...prev, { productId: null, qty: 1 }])}
                        >
                            <Plus className="h-3.5 w-3.5" />
                            <span>Thêm sản phẩm</span>
                        </button>
                    </div>

                    <div className="overflow-x-auto rounded-2xl border border-slate-300">
                        <table className="w-full text-left text-xs">
                            <thead className="bg-slate-100 text-slate-700 uppercase font-bold border-b border-slate-300">
                                <tr>
                                    <th className="p-3">Sản phẩm (SKU)</th>
                                    <th className="p-3 text-right">Tồn Vật Lý</th>
                                    <th className="p-3 text-right">{orderType === 'RTV' ? 'Cách Ly / Hợp Lệ RTV' : 'Khả Dụng'}</th>
                                    <th className="p-3 text-center w-28">Số Lượng Xuất</th>
                                    <th className="p-3 text-right">Còn Lại Sau Xuất</th>
                                    <th className="p-3 text-center w-12" />
                                </tr>
                            </thead>
                            <tbody className="divide-y divide-slate-200">
                                {items.map((item, index) => {
                                    const p = products.find(p => p.productId === item.productId);
                                    const maxForRow = getMaxQtyForOrder(p);
                                    const remainingAvailable = p ? maxForRow - item.qty : 0;
                                    return (
                                        <tr key={index} className="hover:bg-slate-50/80">
                                            <td className="p-3 min-w-56">
                                                <select
                                                    aria-label={`Sản phẩm ${index + 1}`}
                                                    className={inputClass}
                                                    value={item.productId ?? ''}
                                                    required
                                                    disabled={saving}
                                                    onChange={e => setItems(prev => prev.map((i, n) => n === index ? { productId: Number(e.target.value), qty: 1 } : i))}
                                                >
                                                    <option value="" disabled>Chọn sản phẩm từ danh mục tồn kho</option>
                                                    {products
                                                        .filter(prod => prod.productId === item.productId || !items.some(i => i.productId === prod.productId))
                                                        .map(prod => (
                                                            <option key={prod.productId} value={prod.productId}>
                                                                {prod.name} ({prod.sku}) — {orderType === 'RTV' ? 'RTV' : 'Khả dụng'}: {getMaxQtyForOrder(prod)} {prod.unit}
                                                            </option>
                                                        ))}
                                                </select>
                                            </td>

                                            <td className="p-3 text-right font-bold tabular-nums text-slate-800">
                                                {p ? `${p.onHandQty.toLocaleString('vi-VN')} ${p.unit}` : '—'}
                                            </td>

                                            <td className="p-3 text-right font-black tabular-nums text-blue-700">
                                                {p ? `${maxForRow.toLocaleString('vi-VN')} ${p.unit}` : '—'}
                                            </td>

                                            <td className="p-3 text-center">
                                                <div className="flex items-center gap-1 justify-center">
                                                    <input
                                                        aria-label={`Số lượng xuất ${index + 1}`}
                                                        type="number"
                                                        min={1}
                                                        max={maxForRow || 1}
                                                        step={1}
                                                        required
                                                        disabled={saving || !p}
                                                        className="w-20 p-1.5 text-center font-bold font-mono text-xs rounded-lg border border-slate-300 focus:outline-none focus:border-blue-600"
                                                        value={item.qty || ''}
                                                        onChange={e => {
                                                            const val = parseInt(e.target.value, 10) || 1;
                                                            setItems(prev => prev.map((i, n) => n === index ? { ...i, qty: val } : i));
                                                        }}
                                                    />
                                                    <span className="text-[11px] font-bold text-slate-600">{p?.unit}</span>
                                                </div>
                                            </td>

                                            <td className="p-3 text-right font-mono font-bold text-emerald-700 tabular-nums">
                                                {p ? `${Math.max(0, remainingAvailable).toLocaleString('vi-VN')} ${p.unit}` : '—'}
                                            </td>

                                            <td className="p-3 text-center">
                                                <button
                                                    type="button"
                                                    aria-label={`Xóa sản phẩm ${index + 1}`}
                                                    disabled={saving}
                                                    onClick={() => setItems(prev => prev.filter((_, n) => n !== index))}
                                                    className="p-1 rounded text-slate-400 hover:text-rose-600 cursor-pointer"
                                                >
                                                    <Trash2 className="h-4 w-4" />
                                                </button>
                                            </td>
                                        </tr>
                                    );
                                })}
                            </tbody>
                        </table>
                        {items.length === 0 && (
                            <div className="p-4 text-center text-xs text-slate-500">
                                Chưa có sản phẩm nào được chọn. Nhấn <strong>+ Thêm sản phẩm</strong> ở trên để thêm dòng xuất kho.
                            </div>
                        )}
                    </div>

                    {onOpenGeminiAssistant && items.some(it => {
                        const prod = products.find(pr => pr.productId === it.productId);
                        return prod != null && it.qty > getMaxQtyForOrder(prod);
                    }) && (() => {
                        const offending = items.find(it => {
                            const prod = products.find(pr => pr.productId === it.productId);
                            return prod != null && it.qty > getMaxQtyForOrder(prod);
                        })!;
                        const prod = products.find(pr => pr.productId === offending.productId)!;
                        const maxQty = getMaxQtyForOrder(prod);
                        const whObj = warehouses.find(
                            (w) => Number(w.id) === warehouseId || w.code === `WH0${warehouseId}` || w.code === `WH${warehouseId}`
                        );
                        const whCode = whObj?.code || (warehouseId < 10 ? `WH0${warehouseId}` : `WH${warehouseId}`);
                        const lockedOrReserved = Math.max(0, prod.onHandQty - maxQty);
                        return (
                            <div role="status" className="rounded-xl bg-amber-50 border border-amber-200 p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2.5">
                                <div className="text-xs text-amber-900 space-y-0.5">
                                    <div className="font-bold flex items-center gap-1.5">
                                        <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0" />
                                        <span>
                                            [{prod.sku}] chỉ còn {maxQty.toLocaleString('vi-VN')} {prod.unit} {orderType === 'RTV' ? 'đủ điều kiện trả NCC' : 'khả dụng'} (cần xuất {offending.qty.toLocaleString('vi-VN')} {prod.unit})
                                        </span>
                                    </div>
                                    <p className="text-[11px] text-amber-800 pl-5">
                                        {lockedOrReserved > 0
                                            ? `Tồn vật lý hiện có ${prod.onHandQty.toLocaleString('vi-VN')} ${prod.unit}, nhưng ${lockedOrReserved.toLocaleString('vi-VN')} ${prod.unit} đang bị giữ cho đơn khác hoặc hết hạn/cách ly.`
                                            : `Nhu cầu đang vượt tổng tồn vật lý thực tế (${prod.onHandQty.toLocaleString('vi-VN')} ${prod.unit}).`}
                                    </p>
                                </div>
                                <button
                                    type="button"
                                    onClick={() =>
                                        onOpenGeminiAssistant({
                                            title: `Kora AI — Giải Thích Thiếu Tồn (${prod.sku})`,
                                            warehouseCode: whCode,
                                            sku: prod.sku,
                                            productName: prod.name,
                                            requestedQty: offending.qty,
                                        })
                                    }
                                    className="shrink-0 inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold shadow-xs cursor-pointer transition-colors"
                                >
                                    <Sparkles className="w-3.5 h-3.5" />
                                    <span>Phân tích nguyên nhân bằng Kora AI</span>
                                </button>
                            </div>
                        );
                    })()}
                </div>

                <div>
                    <label className="block text-xs font-bold text-slate-700 mb-1">
                        {orderType === 'RTV' ? 'Ghi Chú Xuất Trả Nhà Cung Cấp:' : 'Ghi Chú Đơn Hàng SO:'}
                    </label>
                    <input
                        className={inputClass}
                        value={notes}
                        onChange={e => setNotes(e.target.value)}
                        placeholder={orderType === 'RTV' ? 'Ghi chú lý do xuất trả (VD: Xuất trả 10 hộp lỗi bao bì theo biên bản PO)...' : 'Ghi chú đơn vị vận chuyển, yêu cầu bốc xếp...'}
                        disabled={saving}
                    />
                </div>

                <div className="flex justify-end gap-3 border-t border-slate-200 pt-3">
                    <button
                        type="button"
                        disabled={saving}
                        onClick={onClose}
                        className="px-4 py-2 rounded-xl border border-slate-300 font-bold text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
                    >
                        Hủy
                    </button>
                    <button
                        type="submit"
                        disabled={loading || saving || !valid || !validReceiver}
                        className={`px-5 py-2.5 rounded-xl font-bold text-xs text-white shadow-md disabled:opacity-40 cursor-pointer transition-all ${orderType === 'RTV'
                            ? 'bg-purple-600 hover:bg-purple-700 shadow-purple-200'
                            : 'bg-blue-600 hover:bg-blue-700 shadow-blue-200'
                            }`}
                    >
                        {saving
                            ? 'Đang tạo...'
                            : orderType === 'RTV'
                                ? 'Tạo Phiếu Xuất Trả (Phát Hành RTV)'
                                : 'Tạo Đơn Xuất Kho (Phát Hành SO)'}
                    </button>
                </div>
            </form>
        </div>
    </div>
);
};
