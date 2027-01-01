package com.radolyn.ayugram.nexogram;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.SRPHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Помощник входа в Telegram по QR-коду:
 * - Свежий getPassword() на каждом вводе 2FA (исключает SRP_ID_INVALID / PASSWORD_HASH_INVALID).
 * - Переключатель показа пароля и кнопка «Новый QR».
 */
public final class NexogramQrLoginHelper {

    public interface AuthCallback {
        void onAuthSuccess(TLGen_auth_Authorization_authorization auth);
    }

    private NexogramQrLoginHelper() {
    }

    public static void showQrLoginDialog(BaseFragment fragment, int currentAccount, AuthCallback callback) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Activity activity = fragment.getParentActivity();
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicBoolean migrating = new AtomicBoolean(false);
        AtomicBoolean twoFaMode = new AtomicBoolean(false);
        final int[] targetDc = {ConnectionsManager.DEFAULT_DATACENTER_ID};
        final String[] lastUrl = {""};

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = AndroidUtilities.dp(18);
        root.setPadding(pad, pad, pad, AndroidUtilities.dp(8));

        TextView hintView = new TextView(activity);
        hintView.setText("Откройте Telegram на другом устройстве → Настройки → Устройства → Подключить устройство и наведите камеру на этот QR-код.");
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hintView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        hintView.setGravity(Gravity.CENTER);
        root.addView(hintView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        ImageView qrImage = new ImageView(activity);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(AndroidUtilities.dp(16));
        qrImage.setBackground(bg);
        int imgPad = AndroidUtilities.dp(12);
        qrImage.setPadding(imgPad, imgPad, imgPad, imgPad);
        root.addView(qrImage, LayoutHelper.createLinear(230, 230, Gravity.CENTER_HORIZONTAL));

        TextView statusView = new TextView(activity);
        statusView.setText("Генерация нового QR-кода...");
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        statusView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        statusView.setGravity(Gravity.CENTER);
        root.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 4));

        LinearLayout twoFaBox = new LinearLayout(activity);
        twoFaBox.setOrientation(LinearLayout.VERTICAL);
        twoFaBox.setVisibility(View.GONE);

        EditText passInput = new EditText(activity);
        passInput.setHint("Облачный пароль (2FA)");
        passInput.setSingleLine(true);
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        passInput.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        twoFaBox.addView(passInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 4));

        CheckBox showPassBox = new CheckBox(activity);
        showPassBox.setText("Показать пароль");
        showPassBox.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        showPassBox.setOnCheckedChangeListener((btn, checked) -> {
            int sel = passInput.getSelectionEnd();
            passInput.setInputType(checked
                    ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
                    : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
            if (sel >= 0) passInput.setSelection(Math.min(sel, passInput.length()));
        });
        twoFaBox.addView(showPassBox, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        Button passSubmit = new Button(activity);
        passSubmit.setText("Войти с паролем");
        twoFaBox.addView(passSubmit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(twoFaBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Вход по QR-коду");
        builder.setView(root);
        builder.setNeutralButton("Копировать ссылку", (d, w) -> {
            if (!lastUrl[0].isEmpty()) {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Nexogram QR Login", lastUrl[0]));
                    Toast.makeText(activity, "Ссылка входа скопирована", Toast.LENGTH_SHORT).show();
                }
            }
        });
        builder.setNegativeButton("Отмена", (d, w) -> cancelled.set(true));

        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(d -> cancelled.set(true));
        dialog.show();

        ConnectionsManager.getInstance(currentAccount).resumeNetworkMaybe();
        ConnectionsManager.getInstance(currentAccount).updateDcSettings();

        Runnable[] pollHolder = new Runnable[1];
        pollHolder[0] = () -> {
            if (cancelled.get() || migrating.get() || twoFaMode.get()) {
                return;
            }
            exportToken(currentAccount, targetDc, cancelled, migrating, twoFaMode, statusView, qrImage, twoFaBox, passInput, passSubmit, lastUrl, pollHolder[0], dialog, callback);
        };
        pollHolder[0].run();
    }

    private static void exportToken(
            int account,
            int[] targetDc,
            AtomicBoolean cancelled,
            AtomicBoolean migrating,
            AtomicBoolean twoFaMode,
            TextView statusView,
            ImageView qrImage,
            LinearLayout twoFaBox,
            EditText passInput,
            Button passSubmit,
            String[] lastUrl,
            Runnable pollRunnable,
            AlertDialog dialog,
            AuthCallback callback
    ) {
        if (cancelled.get() || migrating.get() || twoFaMode.get()) {
            return;
        }
        TLMethod_auth_exportLoginToken req = new TLMethod_auth_exportLoginToken();
        req.api_id = BuildVars.APP_ID;
        req.api_hash = BuildVars.APP_HASH;
        req.except_ids = new ArrayList<>();
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            UserConfig cfg = UserConfig.getInstance(i);
            if (cfg.isClientActivated()) {
                req.except_ids.add(cfg.getClientUserId());
            }
        }

        int flags = ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagEnableUnauthorized;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (cancelled.get() || twoFaMode.get()) {
                return;
            }
            if (error != null) {
                String text = error.text != null ? error.text : "Ошибка";
                if (text.contains("SESSION_PASSWORD_NEEDED")) {
                    enterTwoFaMode(account, targetDc[0], cancelled, twoFaMode, statusView, qrImage, twoFaBox, passInput, passSubmit, dialog, callback);
                    return;
                }
                if (text.contains("AUTH_TOKEN_ALREADY_ACCEPTED") || text.contains("AUTH_TOKEN_EXPIRED")) {
                    statusView.setText("Ожидание подтверждения входа...");
                    AndroidUtilities.runOnUIThread(pollRunnable, 2000);
                    return;
                }
                statusView.setText("Ошибка: " + text + ". Повтор...");
                AndroidUtilities.runOnUIThread(pollRunnable, 3000);
                return;
            }
            if (response instanceof TLGen_auth_LoginToken_loginToken) {
                TLGen_auth_LoginToken_loginToken token = (TLGen_auth_LoginToken_loginToken) response;
                String encoded = Base64.encodeToString(token.token, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
                String url = "tg://login?token=" + encoded;
                if (!url.equals(lastUrl[0])) {
                    lastUrl[0] = url;
                    Bitmap bmp = renderQrBitmap(url, AndroidUtilities.dp(206));
                    if (bmp != null) {
                        qrImage.setImageBitmap(bmp);
                    }
                }
                statusView.setText("Ожидание сканирования QR-кода...");
                AndroidUtilities.runOnUIThread(pollRunnable, 3000);
            } else if (response instanceof TLGen_auth_LoginToken_loginTokenMigrateTo) {
                if (migrating.compareAndSet(false, true)) {
                    TLGen_auth_LoginToken_loginTokenMigrateTo migrate = (TLGen_auth_LoginToken_loginTokenMigrateTo) response;
                    targetDc[0] = migrate.dc_id;
                    ConnectionsManager.getInstance(account).setDefaultDatacenterId(migrate.dc_id);
                    statusView.setText("Авторизация на DC" + migrate.dc_id + "...");
                    importMigratedToken(account, migrate.dc_id, migrate.token, 0, cancelled, migrating, twoFaMode, statusView, qrImage, twoFaBox, passInput, passSubmit, pollRunnable, dialog, callback);
                }
            } else if (response instanceof TLGen_auth_LoginToken_loginTokenSuccess) {
                TLGen_auth_LoginToken_loginTokenSuccess succ = (TLGen_auth_LoginToken_loginTokenSuccess) response;
                if (succ.authorization instanceof TLGen_auth_Authorization_authorization) {
                    cancelled.set(true);
                    dialog.dismiss();
                    callback.onAuthSuccess((TLGen_auth_Authorization_authorization) succ.authorization);
                }
            }
        }), null, null, flags, targetDc[0], ConnectionsManager.ConnectionTypeGeneric, true);
    }

    private static void importMigratedToken(
            int account,
            int dcId,
            byte[] token,
            int attempt,
            AtomicBoolean cancelled,
            AtomicBoolean migrating,
            AtomicBoolean twoFaMode,
            TextView statusView,
            ImageView qrImage,
            LinearLayout twoFaBox,
            EditText passInput,
            Button passSubmit,
            Runnable pollRunnable,
            AlertDialog dialog,
            AuthCallback callback
    ) {
        if (cancelled.get() || twoFaMode.get()) {
            return;
        }
        ConnectionsManager.getInstance(account).resumeNetworkMaybe();
        TLMethod_auth_importLoginToken importReq = new TLMethod_auth_importLoginToken();
        importReq.token = token;
        int importFlags = ConnectionsManager.RequestFlagFailOnServerErrors
                | ConnectionsManager.RequestFlagWithoutLogin
                | ConnectionsManager.RequestFlagTryDifferentDc
                | ConnectionsManager.RequestFlagEnableUnauthorized;

        AtomicBoolean completed = new AtomicBoolean(false);
        AndroidUtilities.runOnUIThread(() -> {
            if (!completed.get() && !cancelled.get() && !twoFaMode.get()) {
                if (attempt < 2) {
                    statusView.setText("Подключение к DC" + dcId + " (попытка " + (attempt + 2) + ")...");
                    importMigratedToken(account, dcId, token, attempt + 1, cancelled, migrating, twoFaMode, statusView, qrImage, twoFaBox, passInput, passSubmit, pollRunnable, dialog, callback);
                } else {
                    migrating.set(false);
                    statusView.setText("Таймаут DC" + dcId + ". Обновляем QR-код...");
                    AndroidUtilities.runOnUIThread(pollRunnable, 1500);
                }
            }
        }, 10000);

        ConnectionsManager.getInstance(account).setDefaultDatacenterId(dcId);
        ConnectionsManager.getInstance(account).sendRequest(
                importReq,
                (impRes, impErr) -> AndroidUtilities.runOnUIThread(() -> {
                    completed.set(true);
                    if (cancelled.get() || twoFaMode.get()) {
                        return;
                    }
                    if (impErr != null) {
                        String errText = impErr.text != null ? impErr.text : "Ошибка DC";
                        if (errText.contains("SESSION_PASSWORD_NEEDED")) {
                            migrating.set(false);
                            enterTwoFaMode(account, dcId, cancelled, twoFaMode, statusView, qrImage, twoFaBox, passInput, passSubmit, dialog, callback);
                            return;
                        }
                        migrating.set(false);
                        statusView.setText("Ошибка DC" + dcId + ": " + errText);
                        AndroidUtilities.runOnUIThread(pollRunnable, 2500);
                        return;
                    }
                    if (impRes instanceof TLGen_auth_LoginToken_loginTokenSuccess) {
                        TLGen_auth_LoginToken_loginTokenSuccess succ = (TLGen_auth_LoginToken_loginTokenSuccess) impRes;
                        if (succ.authorization instanceof TLGen_auth_Authorization_authorization) {
                            cancelled.set(true);
                            ConnectionsManager.getInstance(account).setDefaultDatacenterId(dcId);
                            dialog.dismiss();
                            callback.onAuthSuccess((TLGen_auth_Authorization_authorization) succ.authorization);
                        }
                    } else if (impRes instanceof TLGen_auth_LoginToken_loginTokenMigrateTo) {
                        TLGen_auth_LoginToken_loginTokenMigrateTo nextMig = (TLGen_auth_LoginToken_loginTokenMigrateTo) impRes;
                        ConnectionsManager.getInstance(account).setDefaultDatacenterId(nextMig.dc_id);
                        importMigratedToken(account, nextMig.dc_id, nextMig.token, 0, cancelled, migrating, twoFaMode, statusView, qrImage, twoFaBox, passInput, passSubmit, pollRunnable, dialog, callback);
                    } else {
                        migrating.set(false);
                        AndroidUtilities.runOnUIThread(pollRunnable, 1500);
                    }
                }),
                importFlags
        );
    }

    private static void enterTwoFaMode(
            int account,
            int dcId,
            AtomicBoolean cancelled,
            AtomicBoolean twoFaMode,
            TextView statusView,
            ImageView qrImage,
            LinearLayout twoFaBox,
            EditText passInput,
            Button passSubmit,
            AlertDialog dialog,
            AuthCallback callback
    ) {
        if (!twoFaMode.compareAndSet(false, true)) {
            return;
        }
        qrImage.setVisibility(View.GONE);
        twoFaBox.setVisibility(View.VISIBLE);
        statusView.setText("Аккаунт защищён облачным паролем (2FA). Загрузка подсказки...");

        int flags = ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagEnableUnauthorized;
        TLMethod_account_getPassword hintReq = new TLMethod_account_getPassword();
        ConnectionsManager.getInstance(account).sendRequest(hintReq, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (cancelled.get()) {
                return;
            }
            if (err == null && res instanceof TLGen_account_Password) {
                TLGen_account_Password p = (TLGen_account_Password) res;
                String hint = p.hint != null && !p.hint.isEmpty() ? ("Подсказка: " + p.hint) : "Введите облачный пароль (2FA)";
                statusView.setText(hint);
            } else {
                statusView.setText("Введите облачный пароль (2FA)");
            }
        }), null, null, flags, dcId, ConnectionsManager.ConnectionTypeGeneric, true);

        passSubmit.setOnClickListener(v -> {
            String pw = passInput.getText().toString();
            if (pw.isEmpty()) {
                statusView.setText("Введите пароль!");
                return;
            }
            passSubmit.setEnabled(false);
            statusView.setText("Проверка пароля...");

            // Всегда запрашиваем свежий getPassword() перед проверкой (исключает SRP_ID_INVALID)
            TLMethod_account_getPassword freshReq = new TLMethod_account_getPassword();
            ConnectionsManager.getInstance(account).sendRequest(freshReq, (res, err) -> {
                if (cancelled.get()) {
                    return;
                }
                if (err != null || !(res instanceof TLGen_account_Password)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        passSubmit.setEnabled(true);
                        statusView.setText("Ошибка 2FA: " + (err != null ? err.text : "нет ответа"));
                    });
                    return;
                }
                TLGen_account_Password pwd = (TLGen_account_Password) res;
                if (!(pwd.current_algo instanceof TLGen_PasswordKdfAlgo_passwordKdfAlgoSHA256SHA256PBKDF2HMACSHA512iter100000SHA256ModPow)) {
                    AndroidUtilities.runOnUIThread(() -> {
                        passSubmit.setEnabled(true);
                        statusView.setText("Неподдерживаемый алгоритм 2FA");
                    });
                    return;
                }
                Utilities.globalQueue.postRunnable(() -> {
                    TLGen_PasswordKdfAlgo_passwordKdfAlgoSHA256SHA256PBKDF2HMACSHA512iter100000SHA256ModPow algo =
                            (TLGen_PasswordKdfAlgo_passwordKdfAlgoSHA256SHA256PBKDF2HMACSHA512iter100000SHA256ModPow) pwd.current_algo;
                    byte[] passwordBytes = AndroidUtilities.getStringBytes(pw);
                    byte[] xBytes = SRPHelper.getX(passwordBytes, algo);
                    TLGen_InputCheckPasswordSRP_inputCheckPasswordSRP srp = SRPHelper.startCheck(xBytes, pwd.srp_id, pwd.srp_B, algo);
                    if (srp == null) {
                        AndroidUtilities.runOnUIThread(() -> {
                            passSubmit.setEnabled(true);
                            statusView.setText("Ошибка расчёта SRP");
                        });
                        return;
                    }
                    TLMethod_auth_checkPassword checkReq = new TLMethod_auth_checkPassword();
                    checkReq.password = srp;
                    ConnectionsManager.getInstance(account).sendRequest(checkReq, (authRes, authErr) -> AndroidUtilities.runOnUIThread(() -> {
                        passSubmit.setEnabled(true);
                        if (cancelled.get()) {
                            return;
                        }
                        if (authErr != null) {
                            statusView.setText("Ошибка входа: " + authErr.text);
                            return;
                        }
                        if (authRes instanceof TLGen_auth_Authorization_authorization) {
                            cancelled.set(true);
                            if (dcId != ConnectionsManager.DEFAULT_DATACENTER_ID) {
                                ConnectionsManager.getInstance(account).setDefaultDatacenterId(dcId);
                            }
                            dialog.dismiss();
                            callback.onAuthSuccess((TLGen_auth_Authorization_authorization) authRes);
                        }
                    }), null, null, ConnectionsManager.RequestFlagFailOnServerErrors | ConnectionsManager.RequestFlagWithoutLogin, dcId, ConnectionsManager.ConnectionTypeGeneric, true);
                });
            }, null, null, flags, dcId, ConnectionsManager.ConnectionTypeGeneric, true);
        });
    }

    private static Bitmap renderQrBitmap(String content, int size) {
        try {
            int px = Math.max(size, 420);
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, px, px, hints);
            int width = matrix.getWidth();
            int height = matrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                int offset = y * width;
                for (int x = 0; x < width; x++) {
                    pixels[offset + x] = matrix.get(x, y) ? 0xFF0F172A : Color.WHITE;
                }
            }
            Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bmp.setPixels(pixels, 0, width, 0, 0, width, height);
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
