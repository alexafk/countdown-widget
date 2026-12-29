package com.oneplus.countdownwidget;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 车载蓝牙只读监控工具（零定位权限、零扫描耗电）。
 * 通过监听 ACL 连接/断开与主动校准 HEADSET/A2DP 连接状态，判断用户是否在车内以防误报。
 */
public final class CarBluetoothMonitor {

    private static final String[] CAR_KEYWORDS = {
            "星愿", "geely", "galaxy", "flyme", "car", "auto", "bt", "银河"
    };

    /**
     * 已配对蓝牙设备简要信息。
     */
    public static final class BtDeviceItem {
        public final String address;
        public final String name;

        public BtDeviceItem(String address, String name) {
            this.address = address == null ? "" : address;
            this.name = name == null ? "" : name;
        }
    }

    private CarBluetoothMonitor() {
    }

    /**
     * 检查是否已具备读取已配对蓝牙连接状态权限（Android 12+ 需 BLUETOOTH_CONNECT）。
     */
    public static boolean hasConnectPermission(Context context) {
        if (context == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        return context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static BluetoothAdapter getAdapter(Context context) {
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            return bm != null ? bm.getAdapter() : BluetoothAdapter.getDefaultAdapter();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 列出当前手机已配对的蓝牙设备，常见车机关键词优先排在前面。
     */
    public static List<BtDeviceItem> listBondedDevices(Context context) {
        List<BtDeviceItem> result = new ArrayList<>();
        if (!hasConnectPermission(context)) {
            return result;
        }
        BluetoothAdapter adapter = getAdapter(context);
        if (adapter == null) {
            return result;
        }
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice device : bonded) {
                    if (device == null) {
                        continue;
                    }
                    String addr = device.getAddress();
                    if (addr == null || addr.trim().isEmpty()) {
                        continue;
                    }
                    String name = device.getName();
                    if (name == null || name.trim().isEmpty()) {
                        name = addr;
                    }
                    result.add(new BtDeviceItem(addr.trim(), name.trim()));
                }
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }

        Collections.sort(result, new Comparator<BtDeviceItem>() {
            @Override
            public int compare(BtDeviceItem a, BtDeviceItem b) {
                boolean ak = isLikelyCarName(a.name);
                boolean bk = isLikelyCarName(b.name);
                if (ak != bk) {
                    return ak ? -1 : 1;
                }
                return a.name.toLowerCase(Locale.US).compareTo(b.name.toLowerCase(Locale.US));
            }
        });
        return result;
    }

    private static boolean isLikelyCarName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        String lower = name.toLowerCase(Locale.US);
        for (String kw : CAR_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 处理系统 ACL_CONNECTED / ACL_DISCONNECTED 广播，仅关注用户绑定的车载蓝牙地址。
     */
    public static void onAclChanged(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!GeelyPreferences.isCarBtBound(appCtx) || !hasConnectPermission(appCtx)) {
            return;
        }
        BluetoothDevice device = extractDevice(intent);
        if (device == null) {
            return;
        }
        String targetAddr = GeelyPreferences.getCarBtAddress(appCtx);
        String devAddr;
        try {
            devAddr = device.getAddress();
        } catch (SecurityException e) {
            return;
        } catch (Exception e) {
            return;
        }
        if (devAddr == null || !targetAddr.equalsIgnoreCase(devAddr.trim())) {
            return;
        }
        String action = intent.getAction();
        if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
            GeelyPreferences.onCarBtConnected(appCtx);
            CarRangeWidgetRenderer.renderAllFromCache(appCtx);
            RefreshDiagnostics.recordEvent(appCtx, "CAR_BT", "已连车载蓝牙（在车内）");
        } else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) {
            GeelyPreferences.onCarBtDisconnected(appCtx, System.currentTimeMillis());
            RefreshDiagnostics.recordEvent(appCtx, "CAR_BT", "断开车载蓝牙（已离车）");
        }
    }

    @SuppressWarnings("deprecation")
    private static BluetoothDevice extractDevice(Intent intent) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
            }
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 异步通过 HEADSET 和 A2DP Profile 校准当前是否正连接目标车载蓝牙。
     */
    public static void syncCurrentConnectionAsync(Context context, final Runnable onDone) {
        if (context == null) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        final Context appCtx = context.getApplicationContext();
        if (!GeelyPreferences.isCarBtBound(appCtx) || !hasConnectPermission(appCtx)) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        final BluetoothAdapter adapter = getAdapter(appCtx);
        if (adapter == null) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        try {
            if (!adapter.isEnabled()) {
                GeelyPreferences.setBtInCarSynced(appCtx, false, System.currentTimeMillis());
                CarRangeWidgetRenderer.renderAllFromCache(appCtx);
                if (onDone != null) {
                    onDone.run();
                }
                return;
            }
        } catch (SecurityException e) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        } catch (Exception e) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }

        final String targetAddr = GeelyPreferences.getCarBtAddress(appCtx);
        final int[] profiles = { BluetoothProfile.HEADSET, BluetoothProfile.A2DP };
        final AtomicInteger remaining = new AtomicInteger(profiles.length);
        final AtomicBoolean foundConnected = new AtomicBoolean(false);

        for (final int profileType : profiles) {
            boolean requested = false;
            try {
                requested = adapter.getProfileProxy(appCtx, new BluetoothProfile.ServiceListener() {
                    @Override
                    public void onServiceConnected(int profile, BluetoothProfile proxy) {
                        try {
                            List<BluetoothDevice> devices = proxy.getConnectedDevices();
                            if (devices != null) {
                                for (BluetoothDevice d : devices) {
                                    if (d == null) {
                                        continue;
                                    }
                                    String addr = d.getAddress();
                                    if (addr != null && targetAddr.equalsIgnoreCase(addr.trim())) {
                                        foundConnected.set(true);
                                        break;
                                    }
                                }
                            }
                        } catch (SecurityException ignored) {
                        } catch (Exception ignored) {
                        } finally {
                            try {
                                adapter.closeProfileProxy(profile, proxy);
                            } catch (Exception ignored) {
                            }
                            if (remaining.decrementAndGet() == 0) {
                                finalizeSync(appCtx, foundConnected.get(), onDone);
                            }
                        }
                    }

                    @Override
                    public void onServiceDisconnected(int profile) {
                    }
                }, profileType);
            } catch (SecurityException ignored) {
            } catch (Exception ignored) {
            }
            if (!requested) {
                if (remaining.decrementAndGet() == 0) {
                    finalizeSync(appCtx, foundConnected.get(), onDone);
                }
            }
        }
    }

    private static void finalizeSync(Context appCtx, boolean connected, Runnable onDone) {
        GeelyPreferences.setBtInCarSynced(appCtx, connected, System.currentTimeMillis());
        CarRangeWidgetRenderer.renderAllFromCache(appCtx);
        if (onDone != null) {
            onDone.run();
        }
    }
}
