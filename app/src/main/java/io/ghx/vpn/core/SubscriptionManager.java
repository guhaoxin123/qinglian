package io.ghx.vpn.core;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.ghx.vpn.net.Downloader;
import io.ghx.vpn.sub.ClashYaml;
import io.ghx.vpn.sub.Node;
import io.ghx.vpn.sub.SubParser;

/** 订阅的拉取、格式识别、缓存与自动更新判定。 */
public final class SubscriptionManager {

    private final Context ctx;
    private final ProfileStore store;
    /** Shared request ordering across manual/background managers; guarded by ProfileStore.LOCK. */
    private static long refreshSequence;
    private static final java.util.Map<String, Long> REFRESHES = new java.util.HashMap<String, Long>();

    public SubscriptionManager(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.store = new ProfileStore(this.ctx);
    }

    public ProfileStore store() {
        return store;
    }

    public List<Profile> list() {
        return store.load();
    }

    /** 拉取并验证后更新 p；调用 update(p) 才持久化。Clash 返回 -1（内核解析）。 */
    public int refresh(Profile p) throws IOException {
        if (!p.hasUrl()) throw new IOException("没有订阅地址");
        synchronized (ProfileStore.LOCK) {
            Profile current = store.byId(store.load(), p.id);
            if (current == null || !sameUrl(current.url, p.url) || !sameUrl(current.ageSecret, p.ageSecret)) throw new IOException("配置已删除或地址已更改");
            p.refreshTicket = ++refreshSequence;
            REFRESHES.put(p.id, p.refreshTicket);
        }
        Downloader.Result r = Downloader.fetch(p.url);
        String identity=SecretStore.open("age:"+p.id,p.ageSecret);
        if(!identity.isEmpty() && android.os.Build.VERSION.SDK_INT<26)throw new IOException("Age 解密需要 Android 8.0 或更新版本 / Age requires Android 8+");
        String raw = AgeDecrypt.decode(r.bytes,identity);
        if (raw.trim().length() == 0) throw new IOException("订阅内容为空");

        final String text;
        final int fmt;
        final int count;
        try {
            text = p.contentForRefresh(raw);
            fmt = SubParser.detect(text);
            count = validatedNodeCount(text, fmt);
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
        // Validate first: unsupported/malformed URI feeds must not replace the last good cache.
        p.content = text;
        p.type = profileType(fmt);
        p.updatedAt = System.currentTimeMillis();
        p.lastError = null;
        Log.i("订阅已更新 " + p.name + " 格式=" + fmt + " 长度=" + text.length());
        return count;
    }

    private static int profileType(int fmt) {
        return fmt == SubParser.FMT_CLASH ? Profile.TYPE_CLASH
                : fmt == SubParser.FMT_SURFBOARD ? Profile.TYPE_SURFBOARD
                : fmt == SubParser.FMT_QL ? Profile.TYPE_QL : Profile.TYPE_URI;
    }

    private static int validatedNodeCount(String text, int fmt) {
        if (fmt == SubParser.FMT_UNKNOWN) {
            String low = text.trim().toLowerCase(java.util.Locale.ROOT);
            if (low.startsWith("<html") || low.startsWith("<!doctype")) {
                throw new IllegalArgumentException("返回的是网页，可能订阅地址失效或需要 UA");
            }
            throw new IllegalArgumentException("无法识别的订阅格式");
        }
        // Apply the same conservative structural checks as file import, not a full YAML validator.
        if (fmt == SubParser.FMT_CLASH) {
            try { DocumentImport.inspect(text); }
            catch (DocumentImport.ImportException e) {
                throw new IllegalArgumentException("Clash 配置内容无效（" + e.problem.name() + "）", e);
            }
            return -1; // Advanced/provider-backed counts still belong to the core.
        }
        int count = SubParser.parseNodes(text, fmt).size();
        if (count == 0) throw new IllegalArgumentException("订阅没有可解析的节点");
        return count;
    }

    /** 收藏/新增订阅。 */
    public Profile add(String name, String url, int autoUpdateMinutes) {
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            // 只有地址时格式未知，等第一次下载成功再定型（之前一律写成 v2ray，界面上会误报）。
            Profile p = new Profile("p" + UUID.randomUUID().toString(), name, url, Profile.TYPE_UNKNOWN);
            p.autoUpdateMinutes = Interval.normalize(autoUpdateMinutes);
            all.add(p);
            store.save(all);
            return p;
        }
    }

    /** Single atomic editor commit. Saving never fetches, selects a node or touches VPN. */
    public Profile editProfile(String id,String name,String url,String identity,int minutes) {
        String label=name==null?"":name.trim(), address=url==null?"":url.trim();
        if(label.isEmpty() || label.length()>200)throw new IllegalArgumentException("名称需为 1–200 字符 / Name must be 1–200 characters");
        if(!address.isEmpty()) {
            try { java.net.URI u=new java.net.URI(address);
                if(!("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme())) || u.getHost()==null || u.getUserInfo()!=null || address.length()>8192)throw new Exception();
            }catch(Exception e){throw new IllegalArgumentException("请输入有效的 http(s) 订阅地址 / Invalid subscription URL");}
        }
        if(id==null && address.isEmpty())throw new IllegalArgumentException("新订阅需要地址 / A new subscription requires a URL");
        if(minutes<0)throw new IllegalArgumentException("更新间隔不能为负数 / Negative update interval");
        if(identity!=null && !identity.isEmpty()) {
            if(address.isEmpty())throw new IllegalArgumentException("Age 私钥用于远程订阅 / Age needs a remote URL");
            if(android.os.Build.VERSION.SDK_INT<26)throw new IllegalArgumentException("Age 解密需要 Android 8.0 或更新版本 / Age requires Android 8+");
            AgeDecrypt.validateIdentity(identity);
        }
        synchronized(ProfileStore.LOCK) {
            List<Profile> all=store.load();Profile current=id==null?new Profile("p"+UUID.randomUUID().toString(),label,address,Profile.TYPE_UNKNOWN):store.byId(all,id);
            if(current==null)throw new IllegalStateException("配置已删除 / Profile was deleted");
            String sealed=identity==null?current.ageSecret:SecretStore.seal("age:"+current.id,identity);
            boolean changed=!sameUrl(current.url,address)||!sameUrl(current.ageSecret,sealed);
            current.name=label;current.url=address;current.ageSecret=sealed;current.autoUpdateMinutes=minutes;
            if(changed){current.lastError=null;REFRESHES.remove(current.id);}
            if(id==null)all.add(current);store.save(all);AutoUpdate.schedule(ctx);return current;
        }
    }

    /** 手动粘贴内容导入；拒绝无法识别或没有可用节点的内容。 */
    public Profile addRaw(String name, String content, int autoUpdateMinutes) {
        String text = SubParser.unwrapBase64(content);
        int fmt = SubParser.detect(text);
        validatedNodeCount(text, fmt);
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            Profile p = new Profile("p" + UUID.randomUUID().toString(), name, "", profileType(fmt));
            p.content = text;
            p.autoUpdateMinutes = Interval.normalize(autoUpdateMinutes);
            p.updatedAt = System.currentTimeMillis();
            all.add(p);
            store.save(all);
            Log.i("订阅已添加 " + p.name + " 格式=" + fmt + " 长度=" + text.length());
            return p;
        }
    }

    /**
     * 从 URL 导入：保存订阅地址和已校验过的内容，保存后即参与自动更新。
     * 内容来自用户已预览的那次下载，因此不重复请求；updatedAt 由这次下载时间决定。
     */
    public Profile addRemote(String name, String url, String content, int autoUpdateMinutes) {
        if (url == null || url.trim().length() == 0) throw new IllegalArgumentException("缺少订阅地址");
        String text = SubParser.unwrapBase64(content);
        int fmt = SubParser.detect(text);
        validatedNodeCount(text, fmt);
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            Profile p = new Profile("p" + UUID.randomUUID().toString(), name, url, profileType(fmt));
            p.content = text;
            p.autoUpdateMinutes = Interval.normalize(autoUpdateMinutes);
            p.updatedAt = System.currentTimeMillis();
            p.lastError = null;
            all.add(p);
            store.save(all);
            AutoUpdate.schedule(ctx);
            Log.i("订阅已从链接导入 " + p.name + " 格式=" + fmt + " 自动=" + p.autoUpdateMinutes + "m");
            return p;
        }
    }

    /** Merge only refresh output; never overwrite settings from a stale worker/UI snapshot. */
    public void update(Profile p) {
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            Profile current = store.byId(all, p.id);
            if (current == null) return; // Deleted while downloading: do not recreate it.
            Long latest = REFRESHES.get(p.id);
            if (p.refreshTicket != 0 && (latest == null || latest.longValue() != p.refreshTicket)) return;
            if (p.refreshTicket == 0 && latest != null) return;
            if (!sameUrl(current.url, p.url) || !sameUrl(current.ageSecret, p.ageSecret)) return;
            if (p.refreshTicket != 0) REFRESHES.remove(p.id);
            else if (p.updatedAt < current.updatedAt) return;
            if (p.lastError == null) {
                try {
                    // Reapply the latest marker under the store lock: conversion may race a download.
                    String text = current.contentForRefresh(p.content);
                    int fmt = SubParser.detect(text);
                    validatedNodeCount(text, fmt);
                    current.content = text;
                    current.type = profileType(fmt);
                    current.updatedAt = p.updatedAt;
                    current.lastError = null;
                } catch (IllegalArgumentException e) {
                    current.lastError = e.getMessage(); // Keep the last valid cache intact.
                    p.lastError = current.lastError;
                }
            } else current.lastError = p.lastError;
            store.save(all);
            AutoUpdate.schedule(ctx);
        }
    }

    private static boolean sameUrl(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    /** Update only this setting, preserving a concurrent refresh's cached content. */
    public void setAutoUpdateMinutes(String id, int minutes) {
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            Profile current = store.byId(all, id);
            if (current == null) return;
            current.autoUpdateMinutes = Interval.normalize(minutes);
            store.save(all);
            AutoUpdate.schedule(ctx);
        }
    }

    /** User-selected conversion of cached text only; never downloads, selects or reloads. */
    public void convertToQl(String id) {
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            Profile current = store.byId(all, id);
            if (current == null) throw new IllegalStateException("配置已删除");
            current.content = io.ghx.vpn.sub.QlParser.wrap(current.content);
            current.reconcileFormat();
            store.save(all);
        }
    }

    public void remove(String id) {
        synchronized (ProfileStore.LOCK) {
            List<Profile> all = store.load();
            for (int i = all.size() - 1; i >= 0; i--) {
                if (all.get(i).id.equals(id)) all.remove(i);
            }
            store.save(all);
            REFRESHES.remove(id);
            AutoUpdate.schedule(ctx);
        }
    }

    /** 需要自动更新的订阅。 */
    public List<Profile> dueForUpdate() {
        List<Profile> out = new ArrayList<Profile>();
        if (new Prefs(ctx).autoUpdateMinutes() <= 0) return out;
        List<Profile> all = store.load();
        long now = System.currentTimeMillis();
        for (int i = 0; i < all.size(); i++) {
            Profile p = all.get(i);
            if (!p.enabled || !p.hasUrl() || Interval.periodMs(p.autoUpdateMinutes) == 0) continue;
            if (!Interval.due(p.updatedAt, p.autoUpdateMinutes, now)) continue;
            out.add(p);
        }
        return out;
    }

    // ---------------- 配置选用 ----------------

    /** 当前选用的配置；未指定时取第一个启用的。 */
    public Profile active() {
        List<Profile> all = store.load();
        String id = new Prefs(ctx).activeProfile();
        if (id != null && id.length() > 0) {
            for (int i = 0; i < all.size(); i++) {
                if (id.equals(all.get(i).id)) return all.get(i);
            }
        }
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).enabled) return all.get(i);
        }
        return null;
    }

    /** 选用某个配置。 */
    public void select(String id) {
        new Prefs(ctx).activeProfile(id);
        Session.invalidate();
    }

    /** 供界面用：某个配置里的节点（Clash 原文也会被解析出来）。 */
    public List<Node> nodesOf(Profile p) {
        if (p == null || p.content == null || p.content.length() == 0) {
            return new ArrayList<Node>();
        }
        String text = p.decodedContent();
        int fmt = SubParser.detect(text);
        if (fmt == SubParser.FMT_CLASH) return ClashYaml.proxies(text);
        return SubParser.parseNodes(text, fmt);
    }

    /** 供界面用：某个配置里的分组（仅 Clash 原文有）。 */
    public List<ClashYaml.Group> groupsOf(Profile p) {
        if (p == null || p.type != Profile.TYPE_CLASH || p.content == null) {
            return new ArrayList<ClashYaml.Group>();
        }
        return ClashYaml.groups(p.decodedContent());
    }

    /** 当前选用配置的节点列表。 */
    public List<Node> collectNodes() {
        return nodesOf(active());
    }

    /** 当前选用配置若是 Clash 原文，返回它（保留其分组与规则）。 */
    public String clashBase() {
        // 调试用：外部 override.yaml 优先，便于不改包直接调配置
        try {
            java.io.File ov = new java.io.File(ctx.getExternalFilesDir(null), "override.yaml");
            if (ov.exists()) {
                String s = ProfileStore.readFile(ov);
                if (s != null && s.trim().length() > 0) return s;
            }
        } catch (Throwable ignored) {
        }
        Profile p = active();
        if (p != null && p.type == Profile.TYPE_CLASH && p.content != null
                && p.content.length() > 0) {
            return p.decodedContent();
        }
        return null;
    }

    /** 生成并写入当前生效的配置文件，返回文件路径。 */
    public File writeRuntimeConfig() { return writeRuntimeConfig(new Prefs(ctx).overrides()); }

    public File writeRuntimeConfig(ConfigOverrides overrides) { return writeRuntimeConfig(overrides, overrides.mode(new Prefs(ctx).mode())); }

    public File writeRuntimeConfig(ConfigOverrides overrides, String effectiveMode) {
        Prefs prefs = new Prefs(ctx);
        List<Node> nodes = collectNodes();
        String base = clashBase();

        ConfigBuilder b = new ConfigBuilder()
                .mode(effectiveMode)
                .overrides(overrides)
                .mixedPort(overrides.integer("mixed-port",7890))
                .allowLan(overrides.bool("allow-lan",false))
                .tun(prefs.tun());
        if (base != null) b.base(base);
        else b.nodes(nodes);

        File f = new File(ctx.getFilesDir(), "runtime.yaml");
        try {
            ProfileStore.writeFile(f, b.build());
        } catch (IOException e) {
            throw new IllegalStateException("写入运行配置失败", e);
        }
        return f;
    }
}
