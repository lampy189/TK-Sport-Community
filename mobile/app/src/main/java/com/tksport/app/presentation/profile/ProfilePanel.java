package com.tksport.app.presentation.profile;

import android.app.DatePickerDialog;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import android.view.View;
import android.widget.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.ApiModels.Profile;
import com.tksport.app.presentation.common.RequestViewModel;
import java.io.*;
import java.util.*;

public final class ProfilePanel {
    private static final String DRAFT = "profileDraft";
    private static final String[] GENDERS = {"", "Male", "Female", "Other"};
    private static final String JPEG = "data:image/jpeg;base64,";
    private final AppCompatActivity activity;
    private final RequestViewModel model;
    private final Spinner gender;
    private final ImageView photo;
    private Profile original;
    private String dob = "", avatar = "";
    private boolean editing, busy, preparing;
    private boolean profileVisible;
    private final androidx.activity.OnBackPressedCallback back = new androidx.activity.OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            if (!busy) discard(() -> bind(original,true));
        }
    };

    public void setVisible(boolean visible) {
        profileVisible = visible;
        back.setEnabled(editing && visible);
    }
    private int generation;

    public ProfilePanel(AppCompatActivity activity, RequestViewModel model) {
        this.activity = activity;
        this.model = model;
        activity.getOnBackPressedDispatcher().addCallback(activity,back);
        gender = activity.findViewById(R.id.edit_gender);
        photo = activity.findViewById(R.id.profile_photo);
        var picker = activity.registerForActivityResult(new ActivityResultContracts.GetContent(),
                uri -> { if (uri != null && editing) loadImage(uri); });
        text(R.id.choose_avatar).setOnClickListener(v -> picker.launch("image/*"));
        text(R.id.clear_avatar).setOnClickListener(v -> { avatar = ""; loadImage(null); });
        text(R.id.edit_profile).setOnClickListener(v -> { if (original != null) edit(original); });
        text(R.id.edit_date).setOnClickListener(v -> pickDate());
        text(R.id.clear_date).setOnClickListener(v -> setDate(""));
        text(R.id.cancel_profile).setOnClickListener(v -> discard(() -> bind(original,true)));
        text(R.id.save_profile).setOnClickListener(v -> {
            Profile p = snapshot();
            if (p.name.trim().length() < 2) {
                text(R.id.edit_name).setError(activity.getString(R.string.profile_invalid));
                text(R.id.edit_name).requestFocus();
                return;
            }
            model.run("saveProfile", () -> model.repository.updateProfile(p));
        });
        setBusy(false);
    }

    private TextView text(int id) { return activity.findViewById(id); }

    public void setBusy(boolean value) {
        busy = value;
        for (int id : new int[]{R.id.edit_profile,R.id.save_profile,R.id.choose_avatar,
                R.id.clear_avatar,R.id.edit_gender,R.id.edit_name,R.id.edit_intro,
                R.id.edit_date,R.id.clear_date,R.id.cancel_profile})
            activity.findViewById(id).setEnabled(!busy && !preparing);
    }

    private void discard(Runnable next) {
        if (!editing) { next.run(); return; }
        new MaterialAlertDialogBuilder(activity).setMessage(R.string.profile_discard)
                .setPositiveButton(R.string.profile_abandon, (d,i) -> next.run())
                .setNegativeButton(R.string.profile_keep,null).show();
    }

    public void refresh() {
        if (!preparing) discard(() -> model.run("loadProfile",model.repository::profile));
    }

    private int index(String value) {
        if ("Male".equalsIgnoreCase(value) || "Nam".equalsIgnoreCase(value)) return 1;
        if ("Female".equalsIgnoreCase(value) || "Nu".equalsIgnoreCase(value) || "Nữ".equalsIgnoreCase(value)) return 2;
        return value.isEmpty() ? 0 : 3;
    }

    private String dateLabel(String iso) {
        return iso.length()<10 ? activity.getString(R.string.profile_unset) :
                iso.substring(8,10)+"/"+iso.substring(5,7)+"/"+iso.substring(0,4);
    }

    public void bind(Profile p, boolean force) {
        if (!force && (editing || original == p)) return;
        original = p;
        Profile draft = (Profile)model.cache.remove(DRAFT);
        if (!force && draft != null) { edit(draft); return; }
        showEditor(false);
        text(R.id.profile_name).setText(p.name);
        text(R.id.profile_detail).setText(p.email);
        text(R.id.profile_role).setText("Player".equalsIgnoreCase(p.role)
                ? activity.getString(R.string.player_caption) : p.role);
        int genderIndex = index(p.gender);
        String personal = p.dob.length() >= 10 ? dateLabel(p.dob) : "";
        if (genderIndex > 0) {
            if (!personal.isEmpty()) personal += "  ·  ";
            personal += gender.getAdapter().getItem(genderIndex);
        }
        text(R.id.profile_personal).setText(personal);
        text(R.id.profile_personal).setVisibility(personal.isEmpty() ? View.GONE : View.VISIBLE);
        text(R.id.profile_intro).setVisibility(p.bio.isEmpty()?View.GONE:View.VISIBLE);
        text(R.id.profile_intro).setText(activity.getString(R.string.profile_about,p.bio));
        text(R.id.profile_ratings).setText(p.skills.isEmpty()?activity.getString(R.string.profile_empty_skills):p.skills);
        avatar = p.avatar;
        loadImage(null);
    }

    private void showEditor(boolean value) {
        editing = value;
        back.setEnabled(value && profileVisible);
        for (int id : new int[]{R.id.profile_identity,R.id.profile_actions})
            activity.findViewById(id).setVisibility(value ? View.GONE : View.VISIBLE);
        activity.findViewById(R.id.profile_view).setVisibility(value?View.GONE:View.VISIBLE);
        activity.findViewById(R.id.profile_editor).setVisibility(value?View.VISIBLE:View.GONE);
    }

    private void edit(Profile p) {
        showEditor(true);
        text(R.id.edit_name).setError(null);
        text(R.id.edit_name).setText(p.name);
        text(R.id.edit_intro).setText(p.bio);
        gender.setSelection(index(p.gender));
        setDate(p.dob);
        avatar = p.avatar;
        loadImage(null);
    }

    private Profile snapshot() {
        return new Profile(text(R.id.edit_name).getText().toString(),original.email,original.role,
                dob,GENDERS[gender.getSelectedItemPosition()],avatar,text(R.id.edit_intro).getText().toString(),original.skills);
    }

    private void setDate(String value) {
        dob = value;
        text(R.id.edit_date).setText(dateLabel(value));
    }

    private void pickDate() {
        Calendar today = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        Calendar date = new GregorianCalendar(today.get(Calendar.YEAR),today.get(Calendar.MONTH),today.get(Calendar.DAY_OF_MONTH));
        long max = date.getTimeInMillis();
        if (dob.length()>=10) date.set(Integer.parseInt(dob.substring(0,4)),
                Integer.parseInt(dob.substring(5,7))-1,Integer.parseInt(dob.substring(8,10)));
        DatePickerDialog dialog = new DatePickerDialog(activity,
                (v,y,m,d) -> setDate(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d)),
                date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(new GregorianCalendar(1920,0,1).getTimeInMillis());
        dialog.getDatePicker().setMaxDate(max);
        dialog.show();
    }

    private Bitmap selected(Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in,null,options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException();
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > 1280)
            options.inSampleSize *= 2;
        try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
            Bitmap image = BitmapFactory.decodeStream(in,null,options);
            if (image == null) throw new IOException();
            float ratio = Math.min(1f,640f/Math.max(image.getWidth(),image.getHeight()));
            return Bitmap.createScaledBitmap(image,Math.max(1,Math.round(image.getWidth()*ratio)),
                    Math.max(1,Math.round(image.getHeight()*ratio)),true);
        }
    }

    private void loadImage(Uri uri) {
        int token = ++generation;
        String source = avatar;
        preparing = uri != null;
        setBusy(busy);
        if (uri == null) {
            photo.setImageResource(R.drawable.ic_player_avatar);
            if (source.isEmpty()) return;
        }
        AppContainer.IMAGES.execute(() -> {
            try {
                Bitmap image;
                String result;
                if (uri != null) {
                    image = selected(uri);
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    if (!image.compress(Bitmap.CompressFormat.JPEG,85,out)) throw new IOException();
                    result = JPEG + Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
                } else {
                    byte[] bytes = source.startsWith(JPEG)
                            ? Base64.decode(source.substring(JPEG.length()),Base64.DEFAULT)
                            : model.repository.avatar(source);
                    image = BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                    if (image == null) throw new IOException();
                    result = source;
                }
                activity.runOnUiThread(() -> {
                    if (token != generation) return;
                    avatar = result;
                    photo.setImageBitmap(image);
                    preparing = false;
                    setBusy(busy);
                });
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    if (token != generation) return;
                    preparing = false;
                    setBusy(busy);
                    if (uri != null) Snackbar.make(photo,R.string.profile_bad_photo,Snackbar.LENGTH_LONG).show();
                });
            }
        });
    }

    public void close() {
        generation++;
        if (editing && activity.isChangingConfigurations()) model.cache.put(DRAFT,snapshot());
    }
}
