import React, { useState, useEffect } from 'react';
import {
  X,
  Plus,
  Shield,
  Loader2,
  AlertCircle,
  Clock,
  Building2,
  Check,
  CheckCircle2,
  Lock,
  User,
  ArrowRight,
  ArrowLeft,
  Info
} from 'lucide-react';
import { UserAccount, UserRole } from '../types';
import { userService } from '../services/userService';
import { warehouseService } from '../../masterdata/services/warehouseService';
import { TempPasswordGenerator } from './TempPasswordGenerator';

interface CreateUserModalProps {
  isOpen: boolean;
  onClose: () => void;
  onAddUser: (user: UserAccount) => void;
  existingUsers?: UserAccount[];
  isAdmin?: boolean;
}

export const CreateUserModal: React.FC<CreateUserModalProps> = ({
  isOpen,
  onClose,
  onAddUser,
  existingUsers,
  isAdmin = true,
}) => {
  // Wizard Step (1: Thông tin & Vai trò, 2: Phân quyền kho, 3: Mật khẩu & Thời hạn)
  const [currentStep, setCurrentStep] = useState<1 | 2 | 3>(1);

  // Step 1: Account Info & Role
  const [username, setUsername] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [role, setRole] = useState<UserRole>('ROLE_OPERATOR');

  // Check duplication against loaded users list
  const cleanUsername = username.trim().toLowerCase();
  const cleanEmail = email.trim().toLowerCase();

  const isUsernameDuplicate = Boolean(
    cleanUsername && existingUsers?.some((u) => u.username.toLowerCase() === cleanUsername)
  );
  const isEmailDuplicate = Boolean(
    cleanEmail && existingUsers?.some((u) => u.email.toLowerCase() === cleanEmail)
  );

  // Step 2: Warehouse Access
  const [warehouseList, setWarehouseList] = useState<{ id: number; code: string; name: string; desc: string }[]>([]);
  const [selectedWarehouseIds, setSelectedWarehouseIds] = useState<number[]>([]);
  const [primaryWarehouseId, setPrimaryWarehouseId] = useState<number>(0);

  // Step 3: Expiry & Password
  const [expiresAt, setExpiresAt] = useState('');
  const [tempPassword, setTempPassword] = useState('');

  // Submission state
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const handleRoleChange = (newRole: UserRole) => {
    if (!isAdmin && newRole !== 'ROLE_OPERATOR') {
      return;
    }
    setRole(newRole);
  };

  useEffect(() => {
    if (isOpen) {
      warehouseService
        .getWarehouses()
        .then((whs) => {
          if (whs && whs.length > 0) {
            const mapped = whs.map((w) => ({
              id: Number(w.id),
              code: w.code,
              name: w.name,
              desc: w.address || w.shortName || 'Chi nhánh kho',
            }));
            setWarehouseList(mapped);
            setSelectedWarehouseIds((prev) => (prev.length > 0 ? prev : [mapped[0].id]));
            setPrimaryWarehouseId((prev) => (prev > 0 ? prev : mapped[0].id));
          }
        })
        .catch(() => {});
    }
  }, [isOpen]);

  if (!isOpen) return null;

  const resetForm = () => {
    setCurrentStep(1);
    setUsername('');
    setFullName('');
    setEmail('');
    setPhone('');
    setRole('ROLE_OPERATOR');
    setSelectedWarehouseIds(warehouseList[0] ? [warehouseList[0].id] : []);
    setPrimaryWarehouseId(warehouseList[0] ? warehouseList[0].id : 0);
    setExpiresAt('');
    setTempPassword('');
    setErrorMessage(null);
  };

  const handleClose = () => {
    resetForm();
    onClose();
  };

  const toggleWarehouse = (id: number) => {
    let next: number[];
    if (selectedWarehouseIds.includes(id)) {
      if (selectedWarehouseIds.length === 1) return; // Luôn giữ ít nhất 1 kho
      next = selectedWarehouseIds.filter((wId) => wId !== id);
      if (primaryWarehouseId === id) {
        setPrimaryWarehouseId(next[0]);
      }
    } else {
      next = [...selectedWarehouseIds, id];
    }
    setSelectedWarehouseIds(next);
  };

  const validateStep1 = () => {
    if (!username.trim()) {
      setErrorMessage('Vui lòng nhập Tên đăng nhập cho nhân viên!');
      return false;
    }
    if (isUsernameDuplicate) {
      setErrorMessage(`Tên đăng nhập '${cleanUsername}' đã tồn tại trong hệ thống! Vui lòng chọn tên khác.`);
      return false;
    }
    if (!fullName.trim()) {
      setErrorMessage('Vui lòng nhập Họ và tên nhân viên!');
      return false;
    }
    if (email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setErrorMessage('Địa chỉ email không đúng định dạng (VD: user@smartwms.vn)!');
      return false;
    }
    if (isEmailDuplicate) {
      setErrorMessage(`Địa chỉ email '${cleanEmail}' đã được sử dụng bởi tài khoản khác! Vui lòng nhập email khác.`);
      return false;
    }
    setErrorMessage(null);
    return true;
  };

  const validateStep2 = () => {
    if (selectedWarehouseIds.length === 0) {
      setErrorMessage('Vui lòng phân quyền ít nhất một chi nhánh kho làm việc!');
      return false;
    }
    setErrorMessage(null);
    return true;
  };

  const validateStep3 = () => {
    if (!tempPassword || tempPassword.trim().length < 6) {
      setErrorMessage('Mật khẩu khởi tạo phải có tối thiểu 6 ký tự!');
      return false;
    }
    setErrorMessage(null);
    return true;
  };

  const handleNextStep = () => {
    if (currentStep === 1) {
      if (validateStep1()) setCurrentStep(2);
    } else if (currentStep === 2) {
      if (validateStep2()) setCurrentStep(3);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!validateStep1() || !validateStep2() || !validateStep3()) return;

    setIsSubmitting(true);
    setErrorMessage(null);

    try {
      const createdUser = await userService.createUser({
        username: username.trim().toLowerCase(),
        password: tempPassword.trim(),
        fullName: fullName.trim(),
        email: email.trim() || `${username.trim().toLowerCase()}@smartwms.vn`,
        phone: phone.trim() || undefined,
        role: role,
        assignedWarehouseIds: selectedWarehouseIds,
        primaryWarehouseId: primaryWarehouseId,
        expiresAt: expiresAt ? new Date(expiresAt + 'T23:59:59Z').toISOString() : undefined,
      });

      if (phone.trim()) {
        createdUser.phone = phone.trim();
      }

      onAddUser(createdUser);
      handleClose();
    } catch (err: any) {
      console.error('Lỗi khởi tạo tài khoản:', err);
      // Lấy thông điệp lỗi chuẩn từ server (tránh hiển thị "Request failed with status code 400")
      const serverMsg =
        err?.response?.data?.message ||
        err?.message ||
        'Không thể khởi tạo tài khoản. Vui lòng thử lại!';

      const cleanMsg = serverMsg.includes('status code')
        ? 'Dữ liệu không hợp lệ hoặc thông tin tài khoản (Tên đăng nhập / Email) đã tồn tại trong hệ thống!'
        : serverMsg;

      setErrorMessage(cleanMsg);

      // Tự động chuyển về Bước 1 nếu lỗi liên quan đến Tên đăng nhập hoặc Email
      if (
        cleanMsg.toLowerCase().includes('tên đăng nhập') ||
        cleanMsg.toLowerCase().includes('username') ||
        cleanMsg.toLowerCase().includes('email') ||
        cleanMsg.toLowerCase().includes('tồn tại') ||
        cleanMsg.toLowerCase().includes('đã được sử dụng')
      ) {
        setCurrentStep(1);
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 backdrop-blur-xs p-3 sm:p-5 overflow-y-auto animate-in fade-in">
      <div className="bg-white border border-slate-200 rounded-3xl w-full max-w-2xl shadow-2xl overflow-hidden my-4 flex flex-col max-h-[92vh]">
        {/* Header */}
        <div className="p-4 sm:p-5 border-b border-slate-200 flex items-center justify-between bg-slate-50 shrink-0">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-2xl bg-blue-600 text-white flex items-center justify-center shadow-md shadow-blue-200 ring-4 ring-blue-50 shrink-0">
              <Shield className="w-5 h-5 text-white" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h2 className="text-base sm:text-lg font-bold text-slate-900">
                  {isAdmin ? 'Thêm Nhân Sự & Cấp Quyền Làm Việc' : 'Đề Xuất Tiếp Nhận Nhân Viên Kho Vận'}
                </h2>
              </div>
              <p className="text-xs text-slate-500">
                {isAdmin
                  ? 'Thiết lập tài khoản, phân quyền kho và thiết bị truy cập'
                  : 'Đăng ký thông tin nhân sự gửi Quản trị viên phê duyệt'}
              </p>
            </div>
          </div>
          <button
            onClick={handleClose}
            className="text-slate-400 hover:text-slate-700 p-2 rounded-xl hover:bg-slate-200 transition-colors cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Wizard Step Indicator Pills */}
        <div className="px-6 py-3 bg-slate-100/70 border-b border-slate-200 flex items-center justify-between gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setCurrentStep(1)}
            className={`flex items-center gap-2 text-xs font-bold py-1.5 px-3 rounded-xl transition-all cursor-pointer ${
              currentStep === 1
                ? 'bg-blue-600 text-white shadow-xs'
                : currentStep > 1
                ? 'bg-blue-100 text-blue-800'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            <div className="w-5 h-5 rounded-full flex items-center justify-center text-xs font-extrabold bg-white/20">
              {currentStep > 1 ? <Check className="w-3.5 h-3.5" /> : '1'}
            </div>
            <span>Thông tin & Vai trò</span>
          </button>

          <div className="h-0.5 flex-1 bg-slate-200 mx-1"></div>

          <button
            type="button"
            onClick={() => {
              if (validateStep1()) setCurrentStep(2);
            }}
            className={`flex items-center gap-2 text-xs font-bold py-1.5 px-3 rounded-xl transition-all cursor-pointer ${
              currentStep === 2
                ? 'bg-blue-600 text-white shadow-xs'
                : currentStep > 2
                ? 'bg-blue-100 text-blue-800'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            <div className="w-5 h-5 rounded-full flex items-center justify-center text-xs font-extrabold bg-white/20">
              {currentStep > 2 ? <Check className="w-3.5 h-3.5" /> : '2'}
            </div>
            <span>Phân quyền kho</span>
          </button>

          <div className="h-0.5 flex-1 bg-slate-200 mx-1"></div>

          <button
            type="button"
            onClick={() => {
              if (validateStep1() && validateStep2()) setCurrentStep(3);
            }}
            className={`flex items-center gap-2 text-xs font-bold py-1.5 px-3 rounded-xl transition-all cursor-pointer ${
              currentStep === 3
                ? 'bg-blue-600 text-white shadow-xs'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            <div className="w-5 h-5 rounded-full flex items-center justify-center text-xs font-extrabold bg-white/20">
              3
            </div>
            <span>Mật khẩu & Thời hạn</span>
          </button>
        </div>

        {/* Form Body */}
        <form onSubmit={handleSubmit} className="p-5 sm:p-6 space-y-4 text-xs overflow-y-auto flex-1">
          {errorMessage && (
            <div className="p-3 bg-rose-50 border border-rose-200 rounded-2xl text-rose-700 flex items-start gap-2.5">
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{errorMessage}</span>
            </div>
          )}

          {/* ================= STEP 1: THÔNG TIN & VAI TRÒ ================= */}
          {currentStep === 1 && (
            <div className="space-y-4 animate-in fade-in duration-150">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                <div>
                  <label className="block text-slate-700 font-bold mb-1">
                    Tên Đăng Nhập <span className="text-rose-500">*</span>
                  </label>
                  <input
                    type="text"
                    placeholder="VD: operator_pda2"
                    value={username}
                    onChange={(e) => {
                      setUsername(e.target.value);
                      if (errorMessage) setErrorMessage(null);
                    }}
                    className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-slate-900 font-mono focus:outline-none focus:ring-2 transition-all ${
                      isUsernameDuplicate
                        ? 'border-rose-400 focus:border-rose-600 focus:ring-rose-500/20 bg-rose-50/20'
                        : 'border-slate-300 focus:ring-blue-500/20 focus:border-blue-600'
                    }`}
                    disabled={isSubmitting}
                    autoFocus
                  />
                  {isUsernameDuplicate ? (
                    <span className="text-[11px] text-rose-600 font-semibold mt-1 flex items-center gap-1">
                      <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                      Tên đăng nhập &apos;{cleanUsername}&apos; đã tồn tại! Vui lòng chọn tên khác.
                    </span>
                  ) : (
                    <span className="text-[11px] text-slate-400 mt-1 block">
                      Dùng để đăng nhập hệ thống và đồng bộ trên thiết bị PDA
                    </span>
                  )}
                </div>
                <div>
                  <label className="block text-slate-700 font-bold mb-1">
                    Họ và Tên Nhân Viên <span className="text-rose-500">*</span>
                  </label>
                  <input
                    type="text"
                    placeholder="VD: Nguyễn Văn Vận Hành"
                    value={fullName}
                    onChange={(e) => {
                      setFullName(e.target.value);
                      if (errorMessage) setErrorMessage(null);
                    }}
                    className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-600 transition-all"
                    disabled={isSubmitting}
                  />
                  <span className="text-[11px] text-slate-400 mt-1 block">Tên hiển thị trên chứng từ kho và nhật ký ca</span>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                <div>
                  <label className="block text-slate-700 font-bold mb-1">Địa Chỉ Email</label>
                  <input
                    type="email"
                    placeholder="VD: pda2@smartwms.vn"
                    value={email}
                    onChange={(e) => {
                      setEmail(e.target.value);
                      if (errorMessage) setErrorMessage(null);
                    }}
                    className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-slate-900 focus:outline-none focus:ring-2 transition-all ${
                      isEmailDuplicate
                        ? 'border-rose-400 focus:border-rose-600 focus:ring-rose-500/20 bg-rose-50/20'
                        : 'border-slate-300 focus:ring-blue-500/20 focus:border-blue-600'
                    }`}
                    disabled={isSubmitting}
                  />
                  {isEmailDuplicate ? (
                    <span className="text-[11px] text-rose-600 font-semibold mt-1 flex items-center gap-1">
                      <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                      Địa chỉ email &apos;{cleanEmail}&apos; đã được sử dụng bởi một tài khoản khác!
                    </span>
                  ) : (
                    <span className="text-[11px] text-slate-400 mt-1 block">Dùng để nhận thông báo và khôi phục tài khoản</span>
                  )}
                </div>
                <div>
                  <label className="block text-slate-700 font-bold mb-1">Số Điện Thoại</label>
                  <input
                    type="text"
                    placeholder="VD: 0988 123 456"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                    className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-slate-900 font-mono focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-600 transition-all"
                    disabled={isSubmitting}
                  />
                </div>
              </div>

              {/* Role Quick Selector Pills (Enterprise SoD) */}
              <div>
                <label className="block text-slate-800 font-bold mb-2">
                  Chọn Vai Trò Tác Nghiệp: <span className="text-rose-500">*</span>
                </label>
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                  <button
                    type="button"
                    onClick={() => handleRoleChange('ROLE_OPERATOR')}
                    className={`p-3 rounded-2xl border text-left transition-all cursor-pointer flex flex-col justify-between ${
                      role === 'ROLE_OPERATOR'
                        ? 'bg-blue-50/80 border-blue-600 ring-2 ring-blue-600/20 shadow-xs'
                        : 'bg-white border-slate-200 hover:border-slate-300'
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <span className="font-bold text-slate-900 text-xs">Thủ Kho / Vận Hành</span>
                      {role === 'ROLE_OPERATOR' && <CheckCircle2 className="w-4 h-4 text-blue-600" />}
                    </div>
                    <span className="text-[11px] text-slate-500 mt-1 block">
                      Tác nghiệp hiện trường trên máy PDA, quét nhận & xuất hàng
                    </span>
                  </button>

                  <button
                    type="button"
                    disabled={!isAdmin}
                    onClick={() => handleRoleChange('ROLE_WAREHOUSE_MANAGER')}
                    className={`p-3 rounded-2xl border text-left transition-all flex flex-col justify-between ${
                      !isAdmin
                        ? 'bg-slate-50 border-slate-200 opacity-50 cursor-not-allowed'
                        : role === 'ROLE_WAREHOUSE_MANAGER'
                        ? 'bg-purple-50/80 border-purple-600 ring-2 ring-purple-600/20 shadow-xs cursor-pointer'
                        : 'bg-white border-slate-200 hover:border-slate-300 cursor-pointer'
                    }`}
                    title={!isAdmin ? 'Chỉ Quản trị viên IT mới có quyền bổ nhiệm Trưởng kho' : undefined}
                  >
                    <div className="flex items-center justify-between">
                      <span className="font-bold text-slate-900 text-xs flex items-center gap-1">
                        {!isAdmin && <Lock className="w-3.5 h-3.5 text-slate-400" />}
                        <span>Trưởng Kho</span>
                      </span>
                      {role === 'ROLE_WAREHOUSE_MANAGER' && <CheckCircle2 className="w-4 h-4 text-purple-600" />}
                    </div>
                    <span className="text-[11px] text-slate-500 mt-1 block">
                      {!isAdmin ? '🔒 Thẩm quyền thuộc Quản Trị Viên Hệ Thống' : 'Điều hành chi nhánh, duyệt đơn nhập xuất, xem giá vốn'}
                    </span>
                  </button>

                  <button
                    type="button"
                    disabled={!isAdmin}
                    onClick={() => handleRoleChange('ROLE_ADMIN')}
                    className={`p-3 rounded-2xl border text-left transition-all flex flex-col justify-between ${
                      !isAdmin
                        ? 'bg-slate-50 border-slate-200 opacity-50 cursor-not-allowed'
                        : role === 'ROLE_ADMIN'
                        ? 'bg-indigo-50/80 border-indigo-600 ring-2 ring-indigo-600/20 shadow-xs cursor-pointer'
                        : 'bg-white border-slate-200 hover:border-slate-300 cursor-pointer'
                    }`}
                    title={!isAdmin ? 'Chỉ Quản trị viên mới có quyền cấp quyền này' : undefined}
                  >
                    <div className="flex items-center justify-between">
                      <span className="font-bold text-slate-900 text-xs flex items-center gap-1">
                        {!isAdmin && <Lock className="w-3.5 h-3.5 text-slate-400" />}
                        <span>Quản Trị Viên Hệ Thống</span>
                      </span>
                      {role === 'ROLE_ADMIN' && <CheckCircle2 className="w-4 h-4 text-indigo-600" />}
                    </div>
                    <span className="text-[11px] text-slate-500 mt-1 block">
                      {!isAdmin ? '🔒 Thẩm quyền thuộc Quản Trị Viên Hệ Thống' : 'Toàn quyền hệ thống, bảo mật tài khoản & phân quyền'}
                    </span>
                  </button>
                </div>

                {!isAdmin && (
                  <div className="mt-2.5 p-2.5 bg-amber-50 border border-amber-200 rounded-xl text-amber-800 text-[11px] font-medium flex items-center gap-2">
                    <Lock className="w-4 h-4 text-amber-600 shrink-0" />
                    <span>Quản lý kho chỉ tạo được tài khoản Thủ kho.</span>
                  </div>
                )}
              </div>
            </div>
          )}

          {/* ================= STEP 2: PHÂN QUYỀN KHO & BẢO MẬT GIÁ ================= */}
          {currentStep === 2 && (
            <div className="space-y-4 animate-in fade-in duration-150">
              {/* Multi-Warehouse Access Selector */}
              <div className="space-y-2 p-3.5 bg-slate-50 border border-slate-200 rounded-2xl">
                <div className="flex items-center justify-between">
                  <label className="text-slate-800 font-bold flex items-center gap-1.5">
                    <Building2 className="w-4 h-4 text-blue-600" />
                    <span>Phân Quyền Chi Nhánh Kho Hàng:</span>
                  </label>
                  <span className="text-2xs text-slate-500 font-medium">
                    Đã chọn <span className="font-bold text-blue-600">{selectedWarehouseIds.length}</span> kho
                  </span>
                </div>

                <div className="space-y-1.5">
                  {warehouseList.map((wh) => {
                    const isChecked = selectedWarehouseIds.includes(wh.id);
                    const isPrimary = primaryWarehouseId === wh.id;

                    return (
                      <div
                        key={wh.id}
                        className={`p-2.5 rounded-xl border flex items-center justify-between transition-colors ${
                          isChecked ? 'bg-white border-blue-200 shadow-2xs' : 'bg-slate-100/60 border-slate-200 opacity-60'
                        }`}
                      >
                        <label className="flex items-center gap-2.5 cursor-pointer flex-1">
                          <input
                            type="checkbox"
                            checked={isChecked}
                            onChange={() => toggleWarehouse(wh.id)}
                            className="rounded border-slate-300 text-blue-600 focus:ring-blue-500 cursor-pointer"
                          />
                          <div>
                            <div className="font-semibold text-slate-900 text-xs flex items-center gap-2">
                              <span>{wh.name}</span>
                              <span className="font-mono text-2xs text-slate-400">({wh.code})</span>
                            </div>
                            <div className="text-2xs text-slate-500">{wh.desc}</div>
                          </div>
                        </label>

                        {isChecked && (
                          <button
                            type="button"
                            onClick={() => setPrimaryWarehouseId(wh.id)}
                            className={`px-2 py-0.5 rounded-lg text-2xs font-semibold border transition-all cursor-pointer ${
                              isPrimary
                                ? 'bg-blue-600 text-white border-blue-600'
                                : 'bg-slate-100 hover:bg-slate-200 text-slate-600 border-slate-300'
                            }`}
                          >
                            {isPrimary ? 'Kho Mặc Định' : 'Đặt Mặc Định'}
                          </button>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          {/* ================= STEP 3: MẬT KHẨU & THỜI HẠN ================= */}
          {currentStep === 3 && (
            <div className="space-y-4 animate-in fade-in duration-150">
              {/* Expiry Date for Seasonal Accounts */}
              <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-2xl">
                <div className="flex items-center justify-between mb-1">
                  <label className="text-slate-800 font-bold flex items-center gap-1.5">
                    <Clock className="w-4 h-4 text-slate-500" />
                    <span>Ngày Hết Hạn Hợp Đồng / Tài Khoản Mùa Vụ</span>
                  </label>
                  {expiresAt && (
                    <button
                      type="button"
                      onClick={() => setExpiresAt('')}
                      className="text-2xs text-blue-600 hover:text-blue-800 underline cursor-pointer"
                    >
                      Không đặt hạn
                    </button>
                  )}
                </div>
                <input
                  type="date"
                  value={expiresAt}
                  onChange={(e) => setExpiresAt(e.target.value)}
                  className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-slate-900 text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-600 transition-all cursor-pointer"
                  disabled={isSubmitting}
                />
                <span className="text-[11px] text-slate-400 mt-1 block">
                  Tài khoản tự động khóa sau ngày này.
                </span>
              </div>

              {/* Temporary Password Component */}
              <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-2xl">
                <TempPasswordGenerator
                  value={tempPassword}
                  onChange={setTempPassword}
                  disabled={isSubmitting}
                />
              </div>
            </div>
          )}

          {/* Footer Navigation Buttons */}
          <div className="flex items-center justify-between gap-3 pt-4 border-t border-slate-200 shrink-0">
            {currentStep > 1 ? (
              <button
                type="button"
                onClick={() => setCurrentStep((prev) => (prev - 1) as 1 | 2)}
                disabled={isSubmitting}
                className="inline-flex items-center gap-1.5 px-4 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-xl transition-colors font-semibold text-xs cursor-pointer"
              >
                <ArrowLeft className="w-3.5 h-3.5" />
                <span>Quay lại</span>
              </button>
            ) : (
              <button
                type="button"
                onClick={handleClose}
                disabled={isSubmitting}
                className="px-4 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-xl transition-colors font-semibold text-xs cursor-pointer"
              >
                Hủy bỏ
              </button>
            )}

            <div className="flex items-center gap-2">
              {currentStep < 3 ? (
                <button
                  type="button"
                  onClick={handleNextStep}
                  className="inline-flex items-center gap-1.5 px-5 py-2.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl font-bold shadow-sm shadow-blue-200 transition-all active:scale-95 text-xs cursor-pointer"
                >
                  <span>Tiếp tục</span>
                  <ArrowRight className="w-3.5 h-3.5" />
                </button>
              ) : (
                <button
                  type="submit"
                  disabled={isSubmitting}
                  className="inline-flex items-center gap-2 px-6 py-2.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl font-bold shadow-md shadow-blue-600/20 transition-all active:scale-95 disabled:opacity-50 disabled:cursor-not-allowed text-xs cursor-pointer"
                >
                  {isSubmitting ? (
                    <>
                      <Loader2 className="w-4 h-4 animate-spin" />
                      <span>{isAdmin ? 'Đang Khởi Tạo...' : 'Đang Gửi Đề Xuất...'}</span>
                    </>
                  ) : (
                    <>
                      <Plus className="w-4 h-4" />
                      <span>{isAdmin ? 'Xác Nhận Tạo Nhân Sự' : 'Gửi Đề Xuất Duyệt Cấp Tài Khoản'}</span>
                    </>
                  )}
                </button>
              )}
            </div>
          </div>
        </form>
      </div>
    </div>
  );
};
