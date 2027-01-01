<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#05050D"
    android:padding="20dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:gap="12dp">

        <TextView
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="JAVIS Permissions"
            android:textColor="#FFFFFF"
            android:textSize="24sp"
            android:textStyle="bold"
            android:layout_marginBottom="12dp" />

        <TextView
            android:id="@+id/statusNotifAccess"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="14dp"
            android:textColor="#FFFFFF"
            android:background="#14142B"
            android:text="Notification Access: Checking..." />

        <Button
            android:id="@+id/btnNotifAccess"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Grant Notification Access"
            android:layout_marginBottom="10dp" />

        <TextView
            android:id="@+id/statusMic"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="14dp"
            android:textColor="#FFFFFF"
            android:background="#14142B"
            android:text="Microphone: Checking..." />

        <Button
            android:id="@+id/btnMic"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Grant Microphone Permission"
            android:layout_marginBottom="10dp" />

        <TextView
            android:id="@+id/statusPostNotif"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="14dp"
            android:textColor="#FFFFFF"
            android:background="#14142B"
            android:text="Notifications: Checking..." />

        <Button
            android:id="@+id/btnPostNotif"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Grant Notifications Permission"
            android:layout_marginBottom="10dp" />

        <TextView
            android:id="@+id/statusBattery"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="14dp"
            android:textColor="#FFFFFF"
            android:background="#14142B"
            android:text="Battery Optimization: Checking..." />

        <Button
            android:id="@+id/btnBattery"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Disable Battery Optimization"
            android:layout_marginBottom="10dp" />

        <TextView
            android:id="@+id/statusExactAlarm"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="14dp"
            android:textColor="#FFFFFF"
            android:background="#14142B"
            android:text="Exact Alarms: Checking..." />

        <Button
            android:id="@+id/btnExactAlarm"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Enable Exact Alarms"
            android:layout_marginBottom="16dp" />

        <Button
            android:id="@+id/btnBackToJavis"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="Continue to JAVIS" />
    </LinearLayout>
</ScrollView>
