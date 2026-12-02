package io.ghx.vpn.ui;
import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import io.ghx.vpn.core.Interval;

/** Cancel and invalid input never mutate settings. No cycling or silent clamping. */
public final class IntervalDialog {
    public interface Saved { void save(int minutes); }
    public static AlertDialog show(final Activity a,int current,final Saved saved) {
        LinearLayout box=Ui.column(a);int pad=Ui.dp(a,20);box.setPadding(pad,0,pad,0);
        final EditText field=new EditText(a);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);field.setSingleLine(true);
        field.setText(String.valueOf(current));field.selectAll();Ui.tintControl(field);box.addView(field);
        box.addView(Ui.text(a,L10n.t(a,"0 = 关闭；其余为分钟数。系统省电可能延迟后台更新。","0 = Off; otherwise minutes. Android battery saving can delay background updates."),12,Ui.TEXT_MID));
        final AlertDialog d=new AlertDialog.Builder(a).setTitle(L10n.t(a,"自动更新（分钟）","Auto update (minutes)"))
            .setView(box).setNegativeButton(L10n.t(a,"取消","Cancel"),null).setPositiveButton(L10n.t(a,"确认","Confirm"),null).create();
        DialogLifetime.bind(a,d,null);d.show();Ui.tintDialog(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){
            try { saved.save(Interval.parseInput(field.getText().toString()));d.dismiss(); }
            catch(RuntimeException e){field.setError(L10n.message(a,e.getMessage()));}
        }});
        return d;
    }
}
