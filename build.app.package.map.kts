const APP_PACKAGE_MAP = {
  whatsapp: { pkg: 'com.whatsapp', label: 'WhatsApp', canReply: true },
  'whatsapp business': { pkg: 'com.whatsapp.w4b', label: 'WhatsApp Business', canReply: true },
  facebook: { pkg: 'com.facebook.katana', label: 'Facebook', canReply: false },
  messenger: { pkg: 'com.facebook.orca', label: 'Messenger', canReply: true },
  gmail: { pkg: 'com.google.android.gm', label: 'Gmail', canReply: false },
  email: { pkg: 'com.google.android.gm', label: 'Gmail', canReply: false },
  tiktok: { pkg: 'com.zhiliaoapp.musically', label: 'TikTok', canReply: false },
  telegram: { pkg: 'org.telegram.messenger', label: 'Telegram', canReply: true },
  sms: { pkg: 'com.google.android.apps.messaging', label: 'SMS', canReply: true },
  messages: { pkg: 'com.google.android.apps.messaging', label: 'Messages', canReply: true },
  youtube: { pkg: 'com.google.android.youtube', label: 'YouTube', canReply: false },
  chrome: { pkg: 'com.android.chrome', label: 'Chrome', canReply: false },
  camera: { pkg: 'com.android.camera2', label: 'Camera', canReply: false },
  settings: { pkg: 'android.settings', label: 'Settings', canReply: false }
};

let lastNotifMeta = { app: '', pkg: '', sender: '', text: '', canReply: false };

window.onPhoneNotification = function(app, sender, text, packageName, canReply) {
  const cleanApp = String(app || 'Phone');
  const cleanSender = String(sender || 'Unknown');
  const cleanText = String(text || '').trim();
  if (!cleanText) return;
  const pkg = String(packageName || '');
  const replyOk = Boolean(canReply);
  lastNotifMeta = { app: cleanApp, pkg, sender: cleanSender, text: cleanText, canReply: replyOk };
  const line = '📩 ' + cleanApp + ' · ' + cleanSender + ': ' + cleanText;
  addMsg(line, 'ai');
  history.push({ role: 'assistant', content: line });
  saveChatHistory();
  const promptReply = replyOk
    ? ('New ' + cleanApp + ' message from ' + cleanSender + ': ' + cleanText + '. Say reply followed by your message.')
    : ('New ' + cleanApp + ' notification from ' + cleanSender + ': ' + cleanText + '. Reply is not supported for ' + cleanApp + '; say open ' + cleanApp + '.');
  enqueueVoiceText(promptReply, null, { resetQueue: false });
};

function parseAppTarget(rawName) {
  const cleaned = String(rawName || '').toLowerCase().trim();
  if (APP_PACKAGE_MAP[cleaned]) return APP_PACKAGE_MAP[cleaned];
  for (const key of Object.keys(APP_PACKAGE_MAP)) {
    if (cleaned.includes(key)) return APP_PACKAGE_MAP[key];
  }
  return null;
}

function speakAndRecordCommandReply(msg) {
  addMsg(msg, 'ai');
  history.push({ role: 'assistant', content: msg });
  saveChatHistory();
  enqueueVoiceText(msg, null, { resetQueue: true });
}

async function handleAppAndNotificationCommands(t, low) {
  const openMatch = low.match(/^(?:please\s+)?open\s+(.+)$/i);
  if (openMatch) {
    const target = parseAppTarget(openMatch[1]);
    if (target && window.Android && typeof window.Android.openApp === 'function') {
      const opened = window.Android.openApp(target.pkg);
      speakAndRecordCommandReply(opened ? ('Opening ' + target.label + '.') : ('Could not open ' + target.label + '.'));
      return true;
    }
  }

  const readMatch = low.match(/^(?:read|check)\s+(?:my\s+)?(gmail|email|facebook|messenger|tiktok|whatsapp|telegram|sms|messages)(?:\s+messages?|\s+notifications?)?$/i);
  if (readMatch && window.Android && typeof window.Android.getNotificationsForApp === 'function') {
    const target = parseAppTarget(readMatch[1]);
    if (target) {
      const raw = window.Android.getNotificationsForApp(target.pkg);
      let list = [];
      try { list = JSON.parse(raw || '[]'); } catch (e) {}
      if (!Array.isArray(list) || !list.length) {
        speakAndRecordCommandReply('No recent ' + target.label + ' notifications stored.');
        return true;
      }
      const summary = list.slice(0, 3).map(m => (m.sender || target.label) + ': ' + m.text).join('. ');
      speakAndRecordCommandReply('Latest ' + target.label + ': ' + summary);
      return true;
    }
  }

  const replyMatch = t.match(/^reply(?:\s+to\s+\w+)?\s+(.+)$/i);
  if (replyMatch) {
    const outText = replyMatch[1].trim();
    const bridgeCanReply = (window.Android && typeof window.Android.canReplyToLast === 'function')
      ? window.Android.canReplyToLast()
      : lastNotifMeta.canReply;
    if (!bridgeCanReply) {
      const appName = lastNotifMeta.app || 'that app';
      const pkg = lastNotifMeta.pkg || APP_PACKAGE_MAP.gmail.pkg;
      speakAndRecordCommandReply('Reply is not supported for ' + appName + '. Say "open ' + appName + '" to open it.');
      if (pkg && window.Android && typeof window.Android.openApp === 'function') {
        lastNotifMeta.pendingOpenPkg = pkg;
      }
      return true;
    }
    if (window.Android && typeof window.Android.replyToLast === 'function') {
      const ok = window.Android.replyToLast(outText);
      speakAndRecordCommandReply(ok ? ('Replied: "' + outText + '"') : 'Could not send reply to last notification.');
      return true;
    }
  }

  return false;
}

function scheduleNativeExactReminderIfPresent(title, triggerAtMs) {
  if (window.Android && typeof window.Android.setReminder === 'function') {
    try {
      const alarmId = window.Android.setReminder(title, Number(triggerAtMs));
      return alarmId !== null && alarmId !== undefined && Number(alarmId) > 0;
    } catch (e) {
      return false;
    }
  }
  return false;
}
