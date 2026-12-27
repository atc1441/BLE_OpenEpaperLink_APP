package de.atc1441.oepllink.ui;

import android.content.Context;

import de.atc1441.oepllink.R;

/**
 * How a transfer ended, in the reader's language.
 * <p>
 * The result is stored as a bare word - "ok", "unchanged", anything else meaning it failed -
 * because that is what the transfer code deals in and what a log should hold. Two screens show
 * it to a person, and one of them used to print the stored word as it stood: a German settings
 * list with "unchanged" in the middle of it. One place for the words keeps that from happening
 * again.
 */
final class TransferResult {

    private TransferResult() {
    }

    static String inWords(final Context context, final String result) {
        if (result == null || result.isEmpty()) {
            return "";
        }
        switch (result) {
            case "ok":
                return context.getString(R.string.oepl_info_result_ok);
            case "unchanged":
                return context.getString(R.string.oepl_info_result_unchanged);
            default:
                return context.getString(R.string.oepl_info_result_failed);
        }
    }
}
