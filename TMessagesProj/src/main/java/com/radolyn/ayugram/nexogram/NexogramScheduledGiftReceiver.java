package com.radolyn.ayugram.nexogram;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.util.ArrayList;
import java.util.List;

/**
 * Scheduled Star Gift sender + zero-cost dry-run validator.
 * Uses native TL_inputInvoiceStarGift (supports hide_name, include_upgrade, message + custom emoji entities).
 */
public class NexogramScheduledGiftReceiver extends BroadcastReceiver {

    private static final String PREFS = "nexogram_scheduled_gifts";

    public static TLRPC.TL_inputInvoiceStarGift buildInvoice(
            int account,
            long giftId,
            long dialogId,
            boolean anonymous,
            boolean upgrade,
            String text,
            List<NexogramScheduledGiftLogic.EmojiEntityRecord> emojiRecords
    ) {
        TLRPC.TL_inputInvoiceStarGift invoice = new TLRPC.TL_inputInvoiceStarGift();
        invoice.gift_id = giftId;
        invoice.peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        invoice.hide_name = anonymous;
        invoice.include_upgrade = upgrade;
        if (!TextUtils.isEmpty(text)) {
            TLRPC.TL_textWithEntities twe = new TLRPC.TL_textWithEntities();
            twe.text = text;
            if (emojiRecords != null && !emojiRecords.isEmpty()) {
                for (NexogramScheduledGiftLogic.EmojiEntityRecord r : emojiRecords) {
                    TLRPC.TL_messageEntityCustomEmoji ce = new TLRPC.TL_messageEntityCustomEmoji();
                    ce.offset = r.offset;
                    ce.length = r.length;
                    ce.document_id = r.documentId;
                    twe.entities.add(ce);
                }
            }
            invoice.message = twe;
            invoice.flags |= 2;
        }
        return invoice;
    }

    public static List<NexogramScheduledGiftLogic.EmojiEntityRecord> extractEmojiRecords(TLRPC.TL_textWithEntities msg) {
        List<NexogramScheduledGiftLogic.EmojiEntityRecord> out = new ArrayList<>();
        if (msg == null || msg.entities == null) return out;
        for (TLRPC.MessageEntity e : msg.entities) {
            if (e instanceof TLRPC.TL_messageEntityCustomEmoji) {
                TLRPC.TL_messageEntityCustomEmoji ce = (TLRPC.TL_messageEntityCustomEmoji) e;
                out.add(new NexogramScheduledGiftLogic.EmojiEntityRecord(ce.offset, ce.length, ce.document_id));
            }
        }
        return out;
    }

    /**
     * Real server-side dry-run check via payments.getPaymentForm (NEVER calls payments.sendStarsForm!).
     */
    public static void runDryRunValidation(
            Context ctx,
            int account,
            long giftId,
            long dialogId,
            boolean anonymous,
            boolean upgrade,
            TLRPC.TL_textWithEntities message,
            Runnable onDone
    ) {
        if (ctx == null) {
            if (onDone != null) onDone.run();
            return;
        }
        final String text = message != null && message.text != null ? message.text : "";
        final List<NexogramScheduledGiftLogic.EmojiEntityRecord> emojis = extractEmojiRecords(message);
        final TLRPC.TL_inputInvoiceStarGift invoice = buildInvoice(account, giftId, dialogId, anonymous, upgrade, text, emojis);

        TLRPC.TL_payments_getPaymentForm req = new TLRPC.TL_payments_getPaymentForm();
        req.invoice = invoice;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (onDone != null) onDone.run();
            if (res instanceof TLRPC.TL_payments_paymentFormStarGift) {
                TLRPC.TL_payments_paymentFormStarGift form = (TLRPC.TL_payments_paymentFormStarGift) res;
                long stars = 0;
                if (form.invoice != null && form.invoice.prices != null) {
                    for (TLRPC.TL_labeledPrice lp : form.invoice.prices) {
                        stars += lp.amount;
                    }
                }
                String summary = NexogramScheduledGiftLogic.formatDryRunSummary(stars, anonymous, upgrade, emojis.size(), text);
                new android.app.AlertDialog.Builder(ctx)
                        .setTitle("Тест отправки подарка")
                        .setMessage(summary)
                        .setPositiveButton("Понятно", null)
                        .show();
            } else {
                String msg = err != null && err.text != null ? err.text : "Не удалось проверить форму";
                Toast.makeText(ctx, "Ошибка проверки: " + msg, Toast.LENGTH_LONG).show();
            }
        }));
    }

    public static String schedule(
            Context ctx,
            int account,
            long giftId,
            long dialogId,
            boolean anonymous,
            boolean upgrade,
            TLRPC.TL_textWithEntities message,
            long triggerAtMs
    ) {
        long now = System.currentTimeMillis();
        String err = NexogramScheduledGiftLogic.validate(giftId, dialogId, triggerAtMs, now);
        if (err != null) {
            return err;
        }
        long id = now;
        String text = message != null && message.text != null ? message.text : "";
        String entitiesRaw = NexogramScheduledGiftLogic.serializeEntities(extractEmojiRecords(message));

        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit()
                .putInt("acc_" + id, account)
                .putLong("gift_" + id, giftId)
                .putLong("dlg_" + id, dialogId)
                .putBoolean("anon_" + id, anonymous)
                .putBoolean("upg_" + id, upgrade)
                .putString("txt_" + id, text)
                .putString("ent_" + id, entitiesRaw)
                .putLong("at_" + id, triggerAtMs)
                .apply();

        Intent intent = new Intent(ctx, NexogramScheduledGiftReceiver.class);
        intent.putExtra("id", id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, (int) (id & 0x7fffffff), intent, flags);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
                }
            } catch (Throwable t) {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi);
            }
        }
        return null;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        long id = intent.getLongExtra("id", 0L);
        if (id == 0L) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!sp.contains("gift_" + id)) return;

        final int account = sp.getInt("acc_" + id, UserConfig.selectedAccount);
        final long giftId = sp.getLong("gift_" + id, 0L);
        final long dialogId = sp.getLong("dlg_" + id, 0L);
        final boolean anonymous = sp.getBoolean("anon_" + id, false);
        final boolean upgrade = sp.getBoolean("upg_" + id, false);
        final String text = sp.getString("txt_" + id, "");
        final List<NexogramScheduledGiftLogic.EmojiEntityRecord> emojis =
                NexogramScheduledGiftLogic.deserializeEntities(sp.getString("ent_" + id, ""));

        sp.edit()
                .remove("acc_" + id)
                .remove("gift_" + id)
                .remove("dlg_" + id)
                .remove("anon_" + id)
                .remove("upg_" + id)
                .remove("txt_" + id)
                .remove("ent_" + id)
                .remove("at_" + id)
                .apply();

        if (giftId <= 0L || dialogId == 0L) return;
        if (!NexogramScheduledGiftLogic.shouldChargeStars(false)) return;

        final TLRPC.TL_inputInvoiceStarGift invoice = buildInvoice(account, giftId, dialogId, anonymous, upgrade, text, emojis);
        TLRPC.TL_payments_getPaymentForm req = new TLRPC.TL_payments_getPaymentForm();
        req.invoice = invoice;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
            if (!(res instanceof TLRPC.TL_payments_paymentFormStarGift)) {
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(ApplicationLoader.applicationContext,
                                "Не удалось отправить подарок по таймеру", Toast.LENGTH_LONG).show()
                );
                return;
            }
            TLRPC.TL_payments_paymentFormStarGift form = (TLRPC.TL_payments_paymentFormStarGift) res;
            TL_stars.TL_payments_sendStarsForm req2 = new TL_stars.TL_payments_sendStarsForm();
            req2.form_id = form.form_id;
            req2.invoice = invoice;
            ConnectionsManager.getInstance(account).sendRequest(req2, (res2, err2) -> AndroidUtilities.runOnUIThread(() -> {
                if (res2 instanceof TLRPC.TL_payments_paymentResult) {
                    Toast.makeText(ApplicationLoader.applicationContext,
                            "Запланированный подарок отправлен", Toast.LENGTH_SHORT).show();
                } else {
                    String msg = err2 != null && err2.text != null ? err2.text : "ошибка оплаты";
                    Toast.makeText(ApplicationLoader.applicationContext,
                            "Подарок по таймеру не отправлен: " + msg, Toast.LENGTH_LONG).show();
                }
            }));
        });
    }
}
