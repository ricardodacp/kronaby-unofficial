package io.github.ricardodacp.kronabyunofficial;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.ContactsContract;

import java.util.ArrayList;
import java.util.List;

/** Names and phone numbers of the contacts starred as favourites in Android, and of a contact picked by hand. */
final class FavoriteContacts {
    private FavoriteContacts() { }

    static boolean allowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    static List<String> read(Context context) {
        List<String> favorites = new ArrayList<>();
        if (!allowed(context)) return favorites;
        String[] columns = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor cursor = context.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, columns,
                ContactsContract.CommonDataKinds.Phone.STARRED + " = 1", null, null)) {
            while (cursor != null && cursor.moveToNext()) {
                String name = cursor.getString(0);
                String number = cursor.getString(1);
                if (name != null && !name.isBlank() && !favorites.contains(name)) favorites.add(name);
                if (number != null && number.replaceAll("[^0-9]", "").length() >= 6) favorites.add(number);
            }
        } catch (SecurityException | IllegalArgumentException unavailable) {
            return List.of();
        }
        // Starred contacts without a number still count by name.
        try (Cursor cursor = context.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                new String[]{ContactsContract.Contacts.DISPLAY_NAME}, ContactsContract.Contacts.STARRED + " = 1", null, null)) {
            while (cursor != null && cursor.moveToNext()) {
                String name = cursor.getString(0);
                if (name != null && !name.isBlank() && !favorites.contains(name)) favorites.add(name);
            }
        } catch (SecurityException | IllegalArgumentException ignored) { }
        return List.copyOf(favorites);
    }

    /**
     * The contact chosen in the Contacts app. Its name comes with the pick; its numbers only when the app may read
     * contacts, otherwise the name alone is matched.
     */
    static QuietHours.Contact picked(Context context, android.net.Uri uri) {
        String name = null;
        long id = -1;
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                id = cursor.getLong(0);
                name = cursor.getString(1);
            }
        } catch (SecurityException | IllegalArgumentException unavailable) {
            return null;
        }
        List<String> numbers = new ArrayList<>();
        if (id >= 0 && allowed(context)) {
            try (Cursor cursor = context.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?", new String[]{Long.toString(id)}, null)) {
                while (cursor != null && cursor.moveToNext()) numbers.add(cursor.getString(0));
            } catch (SecurityException | IllegalArgumentException ignored) { }
        }
        try {
            return new QuietHours.Contact(name, numbers);
        } catch (IllegalArgumentException empty) {
            return null;
        }
    }

    static int count(Context context) {
        if (!allowed(context)) return -1;
        try (Cursor cursor = context.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                new String[]{ContactsContract.Contacts._ID}, ContactsContract.Contacts.STARRED + " = 1", null, null)) {
            return cursor == null ? 0 : cursor.getCount();
        } catch (SecurityException | IllegalArgumentException unavailable) {
            return -1;
        }
    }
}
