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
import org.telegram.tlgen.TLGen_LabeledPrice;
import org.telegram.tlgen.TLGen_InputInvoice_inputInvoiceStarGift;
import org.telegram.tlgen.TLGen_payments_PaymentForm_paymentFormStarGift;
import org.telegram.tlgen.TLGen_payments_PaymentResult_paymentResult;
import org.telegram.tlgen.TLMethod_payments_getPaymentForm;
import org.telegram.tlgen.TLMethod_payments_sendStarsForm;
import org.telegram.tgnet.tl.TL_stars;

import java.util.ArrayList;
import java.util.List;

/**
 * Scheduled Star Gift sender + zero-cost dry-run validator.
 * Uses native TL_inputInvoiceStarGift (supports hide_name, include_upgrade, message + custom emoji entities).
 */
public class NexogramScheduledGiftReceiver extends BroadcastReceiver {

    private static final String PREFS = "nexogram_scheduled_gifts";

    public static final class ScheduledGiftRecord {
        public final long id;
        public final int account;
        public final long giftId;
        public final long dialogId;
        public final boolean anonymous;
        public final boolean upgrade;
        public final String text;
        public final int emojiCount;
        public final long triggerAtMs;

        public ScheduledGiftRecord(long id, int account, long giftId, long dialogId,
                                   boolean anonymous, boolean upgrade, String text,
                                   int emojiCount, long triggerAtMs) {
            this.id = id;
            this.account = account;
            this.giftId = giftId;
            this.dialogId = dialogId;
            this.anonymous = anonymous;
            this.upgrade = upgrade;
            this.text = text;
            this.emojiCount = emojiCount;
            this.triggerAtMs = triggerAtMs;
        }
    }

    public static List<ScheduledGiftRecord> listScheduledForDialog(Context ctx, long dialogId) {
        List<ScheduledGiftRecord> out = new ArrayList<>();
        if (ctx == null) return out;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        for (String key : sp.getAll().keySet()) {
            if (!key.startsWith("gift_")) continue;
            long id;
            try {
                id = Long.parseLong(key.substring("gift_".length()));
            } catch (NumberFormatException ignored) {
                continue;
            }
            long at = sp.getLong("at_" + id, 0L);
            if (at <= now - 5 * 60_000L) {
                continue;
            }
            long dlg = sp.getLong("dlg_" + id, 0L);
            if (dialogId != 0L && dlg != dialogId) {
                continue;
            }
            long giftId = sp.getLong("gift_" + id, 0L);
            int acc = sp.getInt("acc_" + id, UserConfig.selectedAccount);
            boolean anon = sp.getBoolean("anon_" + id, false);
            boolean upg = sp.getBoolean("upg_" + id, false);
            String txt = sp.getString("txt_" + id, "");
            int emojiCount = NexogramScheduledGiftLogic.deserializeEntities(sp.getString("ent_" + id, "")).size();
            out.add(new ScheduledGiftRecord(id, acc, giftId, dlg, anon, upg, txt, emojiCount, at));
        }
        out.sort((a, b) -> Long.compare(a.triggerAtMs, b.triggerAtMs));
        return out;
    }

    public static void cancelScheduled(Context ctx, long id) {
        if (ctx == null || id == 0L) return;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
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
        Intent intent = new Intent(ctx, NexogramScheduledGiftReceiver.class);
        intent.putExtra("id", id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, (int) (id & 0x7fffffff), intent, flags);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null && pi != null) {
            am.cancel(pi);
        }
    }

    public static TLGen_InputInvoice_inputInvoiceStarGift buildInvoice(
            int account,
            long giftId,
            long dialogId,
            boolean anonymous,
            boolean upgrade,
            String text,
            List<NexogramScheduledGiftLogic.EmojiEntityRecord> emojiRecords
    ) {
        TLGen_InputInvoice_inputInvoiceStarGift invoice = new TLGen_InputInvoice_inputInvoiceStarGift();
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
        final TLGen_InputInvoice_inputInvoiceStarGift invoice = buildInvoice(account, giftId, dialogId, anonymous, upgrade, text, emojis);

        TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
        req.invoice = invoice;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (onDone != null) onDone.run();
            if (res instanceof TLGen_payments_PaymentForm_paymentFormStarGift) {
                TLGen_payments_PaymentForm_paymentFormStarGift form = (TLGen_payments_PaymentForm_paymentFormStarGift) res;
                long stars = 0;
                if (form.invoice != null && form.invoice.prices != null) {
                    for (TLGen_LabeledPrice lp : form.invoice.prices) {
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

        final TLGen_InputInvoice_inputInvoiceStarGift invoice = buildInvoice(account, giftId, dialogId, anonymous, upgrade, text, emojis);
        TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
        req.invoice = invoice;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
            if (!(res instanceof TLGen_payments_PaymentForm_paymentFormStarGift)) {
                AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(ApplicationLoader.applicationContext,
                                "Не удалось отправить подарок по таймеру", Toast.LENGTH_LONG).show()
                );
                return;
            }
            TLGen_payments_PaymentForm_paymentFormStarGift form = (TLGen_payments_PaymentForm_paymentFormStarGift) res;
            TLMethod_payments_sendStarsForm req2 = new TLMethod_payments_sendStarsForm();
            req2.form_id = form.form_id;
            req2.invoice = invoice;
            ConnectionsManager.getInstance(account).sendRequest(req2, (res2, err2) -> AndroidUtilities.runOnUIThread(() -> {
                if (res2 instanceof TLGen_payments_PaymentResult_paymentResult) {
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
