package it.verbale;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;

/** Dà un nome alla registrazione. Vuoto: torna a data e ora. */
final class Rename {
    static void ask(final Activity a, final File dir, final Runnable done) {
        final EditText field = new EditText(a);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(100)});
        field.setHint(Store.date(dir));
        field.setText(Store.read(dir, "title.txt"));
        field.selectAll();
        FrameLayout box = new FrameLayout(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(field);
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("Rinomina")
                .setView(box)
                .setPositiveButton("Salva", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int w) {
                        try {
                            Store.write(dir, "title.txt", field.getText().toString().trim());
                            done.run();
                        } catch (IOException e) {
                            Toast.makeText(a, "Nome non salvato: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Annulla", null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        field.requestFocus();
    }
}
