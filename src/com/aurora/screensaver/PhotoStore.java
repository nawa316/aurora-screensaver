package com.aurora.screensaver;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Reads image files from a folder chosen through the Storage Access Framework. */
public final class PhotoStore {

    private static final int MAX_IMAGES = 600;
    private static final int MAX_DEPTH = 3;

    private static final String[] COLUMNS = new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
    };

    private PhotoStore() {
    }

    public static List<Uri> listImages(Context context, Uri treeUri) {
        List<Uri> images = new ArrayList<Uri>();
        if (treeUri == null) {
            return images;
        }

        ContentResolver resolver = context.getContentResolver();
        ArrayDeque<Node> queue = new ArrayDeque<Node>();
        String rootId;
        try {
            rootId = DocumentsContract.getTreeDocumentId(treeUri);
        } catch (Exception e) {
            return images;
        }
        queue.add(new Node(childUri(treeUri, rootId), 0));

        while (!queue.isEmpty() && images.size() < MAX_IMAGES) {
            Node node = queue.poll();
            Cursor cursor = null;
            try {
                cursor = resolver.query(node.uri, COLUMNS, null, null, null);
                if (cursor == null) {
                    continue;
                }
                while (cursor.moveToNext() && images.size() < MAX_IMAGES) {
                    String id = cursor.getString(0);
                    String mime = cursor.getString(1);
                    if (id == null || mime == null) {
                        continue;
                    }
                    if (mime.startsWith("image/")) {
                        images.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, id));
                    } else if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)
                            && node.depth + 1 < MAX_DEPTH) {
                        queue.add(new Node(childUri(treeUri, id), node.depth + 1));
                    }
                }
            } catch (Exception ignored) {
                // Permission revoked, provider gone, unreadable folder: skip it.
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
        }
        return images;
    }

    /** Decodes a bitmap downsampled to roughly fit the requested size. */
    public static Bitmap decode(Context context, Uri uri, int reqWidth, int reqHeight) {
        ContentResolver resolver = context.getContentResolver();

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream input = null;
        try {
            input = resolver.openInputStream(uri);
            BitmapFactory.decodeStream(input, null, bounds);
        } catch (Exception e) {
            return null;
        } finally {
            closeQuietly(input);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        // Keep the long edge near the screen long edge. Using AND here would
        // leave very tall/wide photos at full resolution and risk an OOM.
        int maxRequested = Math.max(1, Math.max(reqWidth, reqHeight));
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxRequested) {
            sample *= 2;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try {
            input = resolver.openInputStream(uri);
            return BitmapFactory.decodeStream(input, null, options);
        } catch (Exception e) {
            return null;
        } finally {
            closeQuietly(input);
        }
    }

    private static Uri childUri(Uri treeUri, String documentId) {
        return DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId);
    }

    private static void closeQuietly(InputStream input) {
        if (input != null) {
            try {
                input.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static final class Node {
        final Uri uri;
        final int depth;

        Node(Uri uri, int depth) {
            this.uri = uri;
            this.depth = depth;
        }
    }
}
