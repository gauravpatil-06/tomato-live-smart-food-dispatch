import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Camera,
  Check,
  Edit3,
  Loader2,
  Mail,
  MapPin,
  Phone,
  Shield,
  Trash2,
  User,
  X,
} from 'lucide-react';
import { toast } from 'sonner';
import { useAuth } from '../../context/AuthContext';
import { profileService } from '../../services/profileService';
import type { ProfileResponse } from '../../types';
import { extractErrorMessage, formatTime } from '../../utils/format';

const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const MAX_AVATAR_BYTES = 2 * 1024 * 1024;
const PHONE_REGEX = /^$|^[+]?[0-9][0-9\s-]{6,18}$/;

function getAddressLabel(role?: ProfileResponse['role']): string {
  switch (role) {
    case 'CUSTOMER':
      return 'Default Delivery Address';
    case 'RESTAURANT':
      return 'Restaurant Address';
    case 'RIDER':
      return 'Contact Address';
    default:
      return 'Office / Contact Address';
  }
}

function getInitials(name: string): string {
  return name
    .split(' ')
    .map((part) => part[0])
    .filter(Boolean)
    .slice(0, 2)
    .join('')
    .toUpperCase();
}

export const ProfilePage: React.FC = () => {
  const { updateUserSummary } = useAuth();
  const [profile, setProfile] = useState<ProfileResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [editing, setEditing] = useState(false);
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [address, setAddress] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [removingAvatar, setRemovingAvatar] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const syncForm = (p: ProfileResponse) => {
    setName(p.name || '');
    setPhone(p.phone || '');
    setAddress(p.address || '');
  };

  const fetchProfile = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await profileService.getProfile();
      setProfile(data);
      syncForm(data);
      updateUserSummary({ name: data.name, email: data.email, avatarUrl: data.avatarUrl });
    } catch (err) {
      const msg = extractErrorMessage(err, 'Failed to load profile');
      setLoadError(msg);
    } finally {
      setLoading(false);
    }
  }, [updateUserSummary]);

  useEffect(() => {
    fetchProfile();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    return () => {
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl);
      }
    };
  }, [previewUrl]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);

    const trimmedName = name.trim();
    if (trimmedName.length < 2 || trimmedName.length > 80) {
      setFormError('Full name must be between 2 and 80 characters.');
      return;
    }
    const trimmedPhone = phone.trim();
    if (!PHONE_REGEX.test(trimmedPhone)) {
      setFormError('Enter a valid phone number (7 to 19 digits).');
      return;
    }
    const trimmedAddress = address.trim();
    if (trimmedAddress.length > 250) {
      setFormError('Address must be at most 250 characters.');
      return;
    }

    setSaving(true);
    try {
      const updated = await profileService.updateProfile({
        name: trimmedName,
        phone: trimmedPhone,
        address: trimmedAddress,
      });
      setProfile(updated);
      syncForm(updated);
      updateUserSummary({ name: updated.name, avatarUrl: updated.avatarUrl });
      setEditing(false);
      toast.success('Profile updated successfully!');
    } catch (err) {
      const msg = extractErrorMessage(err, 'Could not update profile');
      setFormError(msg);
      toast.error(msg);
    } finally {
      setSaving(false);
    }
  };

  const handleCancelEdit = () => {
    if (profile) {
      syncForm(profile);
    }
    setFormError(null);
    setEditing(false);
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    if (!ALLOWED_TYPES.includes(file.type)) {
      toast.error('Unsupported image format. Please choose a JPEG, PNG, or WebP image.');
      e.target.value = '';
      return;
    }
    if (file.size > MAX_AVATAR_BYTES) {
      toast.error('Image must be smaller than 2 MB.');
      e.target.value = '';
      return;
    }

    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
    }
    setSelectedFile(file);
    setPreviewUrl(URL.createObjectURL(file));
  };

  const clearSelectedPreview = () => {
    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
    }
    setSelectedFile(null);
    setPreviewUrl(null);
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  const handleUploadAvatar = async () => {
    if (!selectedFile) return;
    setUploadingAvatar(true);
    try {
      const updated = await profileService.uploadAvatar(selectedFile);
      setProfile(updated);
      updateUserSummary({ avatarUrl: updated.avatarUrl });
      clearSelectedPreview();
      toast.success('Profile picture updated!');
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to upload profile picture'));
    } finally {
      setUploadingAvatar(false);
    }
  };

  const handleRemoveAvatar = async () => {
    setRemovingAvatar(true);
    try {
      const updated = await profileService.removeAvatar();
      setProfile(updated);
      updateUserSummary({ avatarUrl: null });
      clearSelectedPreview();
      toast.success('Profile picture removed.');
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to remove profile picture'));
    } finally {
      setRemovingAvatar(false);
    }
  };

  if (loading) {
    return (
      <div className="card p-8 flex items-center justify-center gap-3 text-sm text-[#64748B]">
        <Loader2 className="w-5 h-5 animate-spin text-[#E53935]" />
        Loading your profile...
      </div>
    );
  }

  if (loadError || !profile) {
    return (
      <div className="card p-6 space-y-3 border-red-200 bg-red-50/40">
        <p className="text-sm font-semibold text-[#B71C1C]">
          {loadError || 'Unable to load profile details.'}
        </p>
        <button
          onClick={fetchProfile}
          className="px-4 py-2 rounded-xl bg-[#E53935] text-white text-xs font-semibold hover:bg-[#B71C1C] cursor-pointer"
        >
          Retry
        </button>
      </div>
    );
  }

  const displayedAvatar = previewUrl || profile.avatarUrl;

  return (
    <div className="space-y-6">
      {/* Profile Header Card */}
      <div className="card p-6 flex flex-col md:flex-row md:items-center justify-between gap-6">
        <div className="flex flex-col sm:flex-row sm:items-center gap-5">
          <div className="relative w-24 h-24 shrink-0">
            {displayedAvatar ? (
              <img
                src={displayedAvatar}
                alt={profile.name}
                className="w-24 h-24 rounded-full object-cover border-2 border-slate-200 shadow-sm"
              />
            ) : (
              <div className="w-24 h-24 rounded-full bg-red-50 border-2 border-red-100 text-[#E53935] font-extrabold text-2xl flex items-center justify-center">
                {getInitials(profile.name || 'U')}
              </div>
            )}
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              aria-label="Choose profile picture"
              className="absolute bottom-0 right-0 w-8 h-8 rounded-full bg-[#E53935] hover:bg-[#B71C1C] text-white flex items-center justify-center shadow-md transition-colors cursor-pointer"
            >
              <Camera className="w-4 h-4" />
            </button>
            <input
              ref={fileInputRef}
              type="file"
              accept="image/jpeg,image/png,image/webp"
              onChange={handleFileChange}
              className="hidden"
            />
          </div>

          <div className="space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-2xl font-extrabold text-[#172033]">{profile.name}</h2>
              <span className="text-[11px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full bg-red-50 text-[#B71C1C] border border-red-100">
                {profile.role}
              </span>
            </div>
            <p className="text-sm text-[#64748B] flex items-center gap-1.5">
              <Mail className="w-4 h-4 text-[#E53935]" />
              {profile.email}
            </p>
            <p className="text-xs text-[#64748B]">
              Account ID #{profile.id} • Joined {formatTime(profile.createdAt)}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {!editing && (
            <button
              type="button"
              onClick={() => setEditing(true)}
              className="px-4 py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold inline-flex items-center gap-2 transition-colors cursor-pointer"
            >
              <Edit3 className="w-4 h-4" />
              Edit Profile
            </button>
          )}
        </div>
      </div>

      {/* Avatar Upload / Preview Controls */}
      <div className="card p-5 space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="font-bold text-[#172033] text-sm">Profile Picture</h3>
            <p className="text-xs text-[#64748B] mt-0.5">
              JPEG, PNG, or WebP • max 2 MB • stored securely in persistent cloud storage
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="px-3.5 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-[#172033] inline-flex items-center gap-1.5 cursor-pointer"
            >
              <Camera className="w-3.5 h-3.5" />
              {profile.avatarUrl ? 'Replace Photo' : 'Upload Photo'}
            </button>
            {profile.avatarUrl && !selectedFile && (
              <button
                type="button"
                disabled={removingAvatar}
                onClick={handleRemoveAvatar}
                className="px-3.5 py-2 rounded-xl border border-red-200 bg-red-50 hover:bg-red-100 text-xs font-semibold text-[#B71C1C] inline-flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
              >
                {removingAvatar ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Trash2 className="w-3.5 h-3.5" />
                )}
                Remove
              </button>
            )}
          </div>
        </div>

        {selectedFile && (
          <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 flex flex-wrap items-center justify-between gap-3">
            <div className="text-xs text-[#172033]">
              <span className="font-semibold">Preview ready:</span> {selectedFile.name} (
              {(selectedFile.size / 1024).toFixed(0)} KB)
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={uploadingAvatar}
                onClick={clearSelectedPreview}
                className="px-3 py-1.5 rounded-lg border border-slate-200 bg-white text-xs font-semibold text-[#64748B] hover:text-[#172033] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={uploadingAvatar}
                onClick={handleUploadAvatar}
                className="px-3.5 py-1.5 rounded-lg bg-[#16A34A] hover:bg-emerald-700 text-white text-xs font-semibold inline-flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
              >
                {uploadingAvatar ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Check className="w-3.5 h-3.5" />
                )}
                Save Photo
              </button>
            </div>
          </div>
        )}

        {!profile.avatarStorageConfigured && (
          <div className="p-3 rounded-xl bg-amber-50 border border-amber-200 text-xs text-amber-800">
            Persistent image storage is not configured on this server yet. Set{' '}
            <code className="font-mono font-semibold">CLOUDINARY_CLOUD_NAME</code>,{' '}
            <code className="font-mono font-semibold">CLOUDINARY_API_KEY</code>, and{' '}
            <code className="font-mono font-semibold">CLOUDINARY_API_SECRET</code> in backend
            environment variables to enable profile picture uploads.
          </div>
        )}
      </div>

      {/* Contact & Account Details / Edit Form */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <div className="lg:col-span-7 card p-6">
          <h3 className="font-bold text-[#172033] mb-4 flex items-center gap-2">
            <User className="w-4 h-4 text-[#E53935]" />
            {editing ? 'Edit Profile Information' : 'Contact & Profile Details'}
          </h3>

          {editing ? (
            <form onSubmit={handleSave} className="space-y-4">
              {formError && (
                <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-xs font-medium text-[#B71C1C]">
                  {formError}
                </div>
              )}

              <div>
                <label className="block text-xs font-semibold text-[#172033] mb-1.5">
                  Full Name *
                </label>
                <input
                  type="text"
                  required
                  minLength={2}
                  maxLength={80}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#172033] mb-1.5">
                  Email Address (read-only)
                </label>
                <input
                  type="email"
                  disabled
                  value={profile.email}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-sm text-[#64748B] cursor-not-allowed"
                />
                <p className="text-[11px] text-[#64748B] mt-1">
                  Email cannot be changed directly without email verification.
                </p>
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#172033] mb-1.5">
                  Phone Number
                </label>
                <input
                  type="tel"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="e.g. +91 98765 43210"
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#172033] mb-1.5">
                  {getAddressLabel(profile.role)}
                </label>
                <textarea
                  rows={3}
                  maxLength={250}
                  value={address}
                  onChange={(e) => setAddress(e.target.value)}
                  placeholder="Street, Area, City, PIN"
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#E53935]/30 focus:border-[#E53935]"
                />
              </div>

              <div className="flex flex-wrap items-center gap-2.5 pt-2">
                <button
                  type="submit"
                  disabled={saving}
                  className="px-5 py-2.5 rounded-xl bg-[#E53935] hover:bg-[#B71C1C] text-white text-sm font-semibold inline-flex items-center gap-2 disabled:opacity-60 cursor-pointer"
                >
                  {saving ? (
                    <Loader2 className="w-4 h-4 animate-spin" />
                  ) : (
                    <Check className="w-4 h-4" />
                  )}
                  Save Changes
                </button>
                <button
                  type="button"
                  disabled={saving}
                  onClick={handleCancelEdit}
                  className="px-5 py-2.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-sm font-semibold text-[#172033] inline-flex items-center gap-1.5 cursor-pointer"
                >
                  <X className="w-4 h-4" />
                  Cancel
                </button>
              </div>
            </form>
          ) : (
            <dl className="divide-y divide-slate-100 text-sm">
              <div className="py-3 flex flex-col sm:flex-row sm:justify-between gap-1">
                <dt className="text-[#64748B] font-medium">Full Name</dt>
                <dd className="font-semibold text-[#172033]">{profile.name}</dd>
              </div>
              <div className="py-3 flex flex-col sm:flex-row sm:justify-between gap-1">
                <dt className="text-[#64748B] font-medium">Email Address</dt>
                <dd className="font-semibold text-[#172033]">{profile.email}</dd>
              </div>
              <div className="py-3 flex flex-col sm:flex-row sm:justify-between gap-1">
                <dt className="text-[#64748B] font-medium inline-flex items-center gap-1.5">
                  <Phone className="w-3.5 h-3.5" />
                  Phone Number
                </dt>
                <dd className="font-semibold text-[#172033]">
                  {profile.phone || <span className="text-[#64748B] font-normal">Not provided</span>}
                </dd>
              </div>
              <div className="py-3 flex flex-col sm:flex-row sm:justify-between gap-1">
                <dt className="text-[#64748B] font-medium inline-flex items-center gap-1.5">
                  <MapPin className="w-3.5 h-3.5" />
                  {getAddressLabel(profile.role)}
                </dt>
                <dd className="font-semibold text-[#172033] sm:text-right max-w-xs">
                  {profile.address || (
                    <span className="text-[#64748B] font-normal">Not provided</span>
                  )}
                </dd>
              </div>
              <div className="py-3 flex flex-col sm:flex-row sm:justify-between gap-1">
                <dt className="text-[#64748B] font-medium">Last Updated</dt>
                <dd className="text-[#64748B]">
                  {profile.updatedAt ? formatTime(profile.updatedAt) : formatTime(profile.createdAt)}
                </dd>
              </div>
            </dl>
          )}
        </div>

        {/* Account & Role Information Card */}
        <div className="lg:col-span-5 card p-6 space-y-4 h-fit">
          <h3 className="font-bold text-[#172033] flex items-center gap-2">
            <Shield className="w-4 h-4 text-[#16A34A]" />
            Account Information
          </h3>
          <dl className="divide-y divide-slate-100 text-sm">
            <div className="py-2.5 flex justify-between">
              <dt className="text-[#64748B]">Account Role</dt>
              <dd className="font-bold text-[#172033]">{profile.role}</dd>
            </div>
            <div className="py-2.5 flex justify-between">
              <dt className="text-[#64748B]">Account ID</dt>
              <dd className="font-semibold text-[#172033]">#{profile.id}</dd>
            </div>
            <div className="py-2.5 flex justify-between">
              <dt className="text-[#64748B]">Created</dt>
              <dd className="text-[#64748B]">{formatTime(profile.createdAt)}</dd>
            </div>

            {profile.role === 'CUSTOMER' && (
              <div className="py-2.5 flex justify-between">
                <dt className="text-[#64748B]">Total Orders Placed</dt>
                <dd className="font-bold text-[#172033]">{profile.totalOrders ?? 0}</dd>
              </div>
            )}

            {profile.role === 'RESTAURANT' && (
              <>
                <div className="py-2.5 flex justify-between">
                  <dt className="text-[#64748B]">Menu Items</dt>
                  <dd className="font-bold text-[#172033]">{profile.menuItemCount ?? 0}</dd>
                </div>
                <div className="py-2.5 flex justify-between">
                  <dt className="text-[#64748B]">Total Orders</dt>
                  <dd className="font-bold text-[#172033]">{profile.totalOrders ?? 0}</dd>
                </div>
                <div className="py-2.5 flex justify-between">
                  <dt className="text-[#64748B]">Pickup Coords</dt>
                  <dd className="text-xs font-semibold text-[#172033]">
                    {profile.restaurantLocation
                      ? `${profile.restaurantLocation.lat.toFixed(4)}, ${profile.restaurantLocation.lng.toFixed(4)}`
                      : 'Not set'}
                  </dd>
                </div>
              </>
            )}

            {profile.role === 'RIDER' && (
              <>
                <div className="py-2.5 flex justify-between">
                  <dt className="text-[#64748B]">Delivery Capacity</dt>
                  <dd className="font-bold text-[#172033]">
                    {profile.activeAssignmentsCount ?? 0} / {profile.riderCapacity ?? 0}
                  </dd>
                </div>
                <div className="py-2.5 flex justify-between">
                  <dt className="text-[#64748B]">Total Assigned Orders</dt>
                  <dd className="font-bold text-[#172033]">{profile.totalOrders ?? 0}</dd>
                </div>
              </>
            )}
          </dl>
          <p className="text-[11px] text-[#64748B] pt-1">
            Role, account ID, capacity, and security fields are protected and cannot be edited from
            this screen.
          </p>
        </div>
      </div>
    </div>
  );
};
