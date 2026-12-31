package com.radolyn.ayugram.nexogram;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

final class NexogramPng {
    interface Renderer { Bitmap render(); }

    static void export(Context context, String prefix, boolean save, Renderer renderer) {
        Utilities.globalQueue.postRunnable(() -> {
            String name = prefix + "_" + System.currentTimeMillis() + ".png";
            Uri pending = null;
            Bitmap image = null;
            try {
                image = renderer.render();
                if (save && Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                    values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                    values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NexoGram");
                    values.put(MediaStore.Images.Media.IS_PENDING, 1);
                    pending = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                    if (pending == null) throw new IOException();
                    write(image, context.getContentResolver().openOutputStream(pending));
                    values.clear();
                    values.put(MediaStore.Images.Media.IS_PENDING, 0);
                    if (context.getContentResolver().update(pending, values, null, null) < 1) throw new IOException();
                    pending = null;
                    toast(context, "Сохранено в Pictures/NexoGram");
                } else {
                    File file = new File(context.getCacheDir(), name);
                    write(image, new FileOutputStream(file));
                    if (save) {
                        org.telegram.messenger.MediaController.saveFile(file.getPath(), context, 0, name, "image/png");
                        return;
                    }
                    Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
                    send(context, new Intent(Intent.ACTION_SEND).setType("image/png")
                            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                }
            } catch (Exception e) {
                toast(context, "Не удалось создать карточку");
                if (pending != null) {
                    try { context.getContentResolver().delete(pending, null, null); } catch (RuntimeException ignored) {}
                }
            } finally {
                if (image != null) image.recycle();
            }
        });
    }

    private static void write(Bitmap image, OutputStream stream) throws IOException {
        try (OutputStream out = stream) {
            if (out == null || !image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException();
        }
    }

    static void send(Context context, Intent intent) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                context.startActivity(Intent.createChooser(intent, "Поделиться"));
            } catch (RuntimeException error) {
                toast(context, "Нет приложения для отправки");
            }
        });
    }

    static void toast(Context context, String message) {
        AndroidUtilities.runOnUIThread(() -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
    }
}
