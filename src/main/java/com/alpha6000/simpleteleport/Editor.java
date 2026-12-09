package com.alpha6000.simpleteleport;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin editing of shared points through dialogs. The "[編集]" links in the stand's book and the
 * dialog buttons run server-side callbacks, so there are no edit commands to type or guess.
 */
final class Editor {
    private static final String ADMIN_PERMISSION = "simpleteleport.admin";
    /** Shown next to names in the book for admins. */
    static final String EDIT_ICON = "📖";
    private static final ClickCallback.Options BUTTON_OPTIONS = ClickCallback.Options.builder()
            .uses(1).lifetime(Duration.ofMinutes(10)).build();

    private final Plugin plugin;
    private final TeleportBooks books;
    private final TeleportBooks.Teleporter teleporter;
    private final Requests requests;
    private static final String NEW_GROUP = "new";

    Editor(Plugin plugin, TeleportBooks books, Requests requests, TeleportBooks.Teleporter teleporter) {
        this.requests = requests;
        this.plugin = plugin;
        this.books = books;
        this.teleporter = teleporter;
    }

    static boolean canEdit(Player player) {
        return player.isOp() || player.hasPermission(ADMIN_PERMISSION);
    }

    // ---- Links placed in the book

    Component pointLink(String id) {
        return editLink("この地点を編集", player -> openPoint(player, id));
    }

    Component groupLink(String group) {
        return editLink("このグループを編集", player -> openGroup(player, group));
    }

    private Component editLink(String hover, java.util.function.Consumer<Player> open) {
        return Component.text(" " + EDIT_ICON, NamedTextColor.DARK_GRAY)
                .hoverEvent(HoverEvent.showText(Component.text(hover, NamedTextColor.YELLOW)))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player player && canEdit(player)) {
                        open.accept(player);
                    }
                }, options -> options.uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(30))));
    }

    // ---- Point

    void openPoint(Player player, String id) {
        if (!books.exists(id)) {
            Msg.error(player, "この地点はすでに削除されています。");
            reopenBook(player);
            return;
        }
        String name = books.pointName(id);
        String group = books.pointGroup(id);

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button("保存", NamedTextColor.GREEN, "入力した名前とグループで保存", (p, view) ->
                finish(p, books.editPoint(id, text(view, "group"), text(view, "name")),
                        "「" + text(view, "name") + "」を保存しました。", () -> openPoint(p, id))));
        buttons.add(button("テレポート", NamedTextColor.AQUA, "この地点へ移動（確認用）", (p, view) -> {
            Location location = books.pointLocation(id);
            if (location == null) {
                Msg.error(p, "ワールドが見つかりません。");
            } else {
                teleporter.teleport(p, location, books.pointName(id));
            }
        }));
        buttons.add(button("位置を現在地に変更", NamedTextColor.YELLOW, "いま立っている場所に置き換えます", (p, view) ->
                finish(p, books.setPointLocation(id, p.getLocation()), "位置を現在地に変更しました。", () -> openPoint(p, id))));
        buttons.add(button("削除", NamedTextColor.RED, "この地点を削除します", (p, view) ->
                confirm(p, "「" + books.pointName(id) + "」を削除しますか？\n配布済みの本のこの地点も使えなくなります。",
                        () -> finish(p, books.deletePoint(id), "「" + name + "」を削除しました。", () -> openPoint(p, id)),
                        () -> openPoint(p, id))));
        buttons.add(button("↑ 上へ", NamedTextColor.WHITE, "グループ内で1つ上へ", (p, view) ->
                finish(p, books.movePoint(id, -1), null, () -> openPoint(p, id))));
        buttons.add(button("↓ 下へ", NamedTextColor.WHITE, "グループ内で1つ下へ", (p, view) ->
                finish(p, books.movePoint(id, 1), null, () -> openPoint(p, id))));

        show(player, "地点の編集",
                List.of(DialogBody.plainMessage(Component.text("位置: " + books.describe(id), NamedTextColor.GRAY))),
                List.of(textInput("name", "名前", name), textInput("group", "グループ", group)),
                buttons);
    }

    // ---- Group

    void openGroup(Player player, String group) {
        int count = books.idsIn(group).size();
        if (count == 0) {
            Msg.error(player, "このグループには地点がありません。");
            reopenBook(player);
            return;
        }

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button("グループ名を変更", NamedTextColor.GREEN, "入力したグループ名に変更", (p, view) -> {
            String renamed = text(view, "group");
            String renameError = books.renameGroup(group, renamed);
            if (renameError == null) {
                MapSettings.renamed(plugin, group, renamed);
            }
            finish(p, renameError, "グループ名を「" + renamed + "」に変更しました。",
                    () -> openGroup(p, group));
        }));
        buttons.add(button("現在地を地点に追加", NamedTextColor.AQUA, "下の名前で、いま立っている場所を追加", (p, view) -> {
            String pointName = text(view, "point");
            finish(p, books.addPoint(group, pointName, p.getLocation(), p.getName()),
                    "「" + group + "」に「" + pointName + "」を追加しました。", () -> openGroup(p, group));
        }));
        buttons.add(button("地図の表示を保存", NamedTextColor.LIGHT_PURPLE, "Dynmap でこのグループを最初から表示するか", (p, view) -> {
            boolean shown = "shown".equals(view.getText("map"));
            MapSettings.setShownByDefault(plugin, group, shown);
            Msg.ok(p, "「" + group + "」は地図で最初から" + (shown ? "表示" : "非表示") + "になります（数秒で反映）。");
            openGroup(p, group);
        }));
        buttons.add(button("グループを削除", NamedTextColor.RED, "グループ内の地点をすべて削除します", (p, view) ->
                confirm(p, "「" + group + "」の " + count + " か所をすべて削除しますか？\n配布済みの本のこれらの地点も使えなくなります。",
                        () -> finish(p, books.deleteGroup(group), "「" + group + "」を削除しました。", () -> openGroup(p, group)),
                        () -> openGroup(p, group))));

        show(player, "グループの編集",
                List.of(DialogBody.plainMessage(Component.text(count + " か所", NamedTextColor.GRAY))),
                List.of(textInput("group", "グループ名", group), textInput("point", "追加する地点の名前", ""),
                        mapVisibilityInput(MapSettings.shownByDefault(plugin, group))),
                buttons);
    }

    private static DialogInput mapVisibilityInput(boolean shown) {
        return DialogInput.singleOption("map", Component.text("Dynmap で最初から"), List.of(
                        SingleOptionDialogInput.OptionEntry.create("shown", Component.text("表示", NamedTextColor.GREEN), shown),
                        SingleOptionDialogInput.OptionEntry.create("hidden", Component.text("非表示", NamedTextColor.RED), !shown)))
                .width(250)
                .build();
    }

    // ---- Registration requests

    /** For players: opens the form to request their current location as a shared point. */
    Component requestLink() {
        return Component.text("・登録申請", NamedTextColor.DARK_GREEN)
                .hoverEvent(HoverEvent.showText(Component.text("申請する・申請の一覧を見る", NamedTextColor.YELLOW)))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player player) {
                        openRequestHub(player);
                    }
                }, options -> options.uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(30))));
    }

    /** For admins: the pending requests, with their count. */
    Component reviewLink() {
        int count = requests.count();
        return Component.text("・申請 " + count, count > 0 ? NamedTextColor.DARK_RED : NamedTextColor.DARK_GRAY)
                .hoverEvent(HoverEvent.showText(Component.text("登録申請を確認する", NamedTextColor.YELLOW)))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player player && canEdit(player)) {
                        openReviewList(player);
                    }
                }, options -> options.uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(30))));
    }

    /** For players: start a request, or look through the pending ones and cancel their own. */
    void openRequestHub(Player player) {
        List<Requests.Request> pending = requests.all();
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(playerButton("＋ 新しく申請する", NamedTextColor.GREEN, "いる場所を共有地点として申請",
                (p, view) -> openRequestForm(p)));
        for (Requests.Request request : pending.subList(0, Math.min(20, pending.size()))) {
            boolean own = request.playerId().equals(player.getUniqueId());
            buttons.add(playerButton((own ? "★ " : "") + request.name() + "（" + request.group() + "）",
                    own ? NamedTextColor.YELLOW : NamedTextColor.AQUA,
                    own ? "あなたの申請（クリックで詳細・取り消し）" : "申請者: " + request.playerName(),
                    (p, view) -> openPlayerRequest(p, request.id())));
        }
        long mine = pending.stream().filter(request -> request.playerId().equals(player.getUniqueId())).count();
        Component body = Component.text("審査待ちの申請: " + pending.size() + " 件", NamedTextColor.YELLOW)
                .append(Component.text("（あなたの申請 " + mine + " / " + Requests.MAX_PER_PLAYER + "）\n",
                        NamedTextColor.GRAY))
                .append(Component.text("★ はあなたの申請です。押すと取り消せます。", NamedTextColor.GRAY));
        show(player, "登録申請", List.of(DialogBody.plainMessage(body, 300)), List.of(), buttons);
    }

    private void openPlayerRequest(Player player, String requestId) {
        Requests.Request request = requests.get(requestId);
        if (request == null) {
            Msg.error(player, "この申請はすでに処理されています。");
            openRequestHub(player);
            return;
        }
        boolean own = request.playerId().equals(player.getUniqueId());
        Location location = request.location();
        Component body = Component.text("グループ: ", NamedTextColor.GRAY)
                .append(Component.text(request.group() + "\n", NamedTextColor.WHITE))
                .append(Component.text("名前: ", NamedTextColor.GRAY))
                .append(Component.text(request.name() + "\n", NamedTextColor.WHITE))
                .append(Component.text("申請者: ", NamedTextColor.GRAY))
                .append(Component.text(request.playerName(), NamedTextColor.WHITE));
        // Only the requester sees the exact place; others just see that it is pending.
        if (own && location != null && location.getWorld() != null) {
            body = body.append(Component.text("\n場所: ", NamedTextColor.GRAY))
                    .append(Component.text(location.getWorld().getName() + "  " + location.getBlockX() + ", "
                            + location.getBlockY() + ", " + location.getBlockZ(), NamedTextColor.WHITE));
        }
        if (!request.comment().isBlank()) {
            body = body.append(Component.text("\nコメント: ", NamedTextColor.GRAY))
                    .append(Component.text(request.comment(), NamedTextColor.WHITE));
        }

        List<ActionButton> buttons = new ArrayList<>();
        if (own) {
            buttons.add(playerButton("取り消す", NamedTextColor.RED, "この申請を取り消します", (p, view) ->
                    confirmFor(p, "「" + request.name() + "」の申請を取り消しますか？", "はい、取り消す", () -> {
                        Requests.Request current = requests.get(requestId);
                        if (current == null || !current.playerId().equals(p.getUniqueId())) {
                            Msg.error(p, "この申請はすでに処理されています。");
                        } else {
                            requests.remove(requestId);
                            Msg.warn(p, "「" + request.name() + "」の申請を取り消しました。");
                        }
                        openRequestHub(p);
                    }, () -> openPlayerRequest(p, requestId))));
        }
        buttons.add(playerButton("一覧に戻る", NamedTextColor.WHITE, "申請の一覧へ", (p, view) -> openRequestHub(p)));
        show(player, own ? "あなたの申請" : "申請の内容", List.of(DialogBody.plainMessage(body, 300)), List.of(), buttons);
    }

    /** A yes/no dialog whose buttons any player may press. */
    private void confirmFor(Player player, String question, String yesLabel, Runnable yes, Runnable no) {
        ActionButton yesButton = playerButton(yesLabel, NamedTextColor.RED, "元に戻せません", (p, view) -> yes.run());
        ActionButton noButton = playerButton("やめる", NamedTextColor.WHITE, "前の画面に戻る", (p, view) -> no.run());
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("確認", NamedTextColor.RED))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(question))))
                        .build())
                .type(DialogType.confirmation(yesButton, noButton)));
        player.showDialog(dialog);
    }

    void openRequestForm(Player player) {
        if (!player.hasPermission("simpleteleport.book.use")) {
            Msg.error(player, "共有テレポートを使う権限がありません。");
            return;
        }
        List<SingleOptionDialogInput.OptionEntry> groups = new ArrayList<>();
        for (String group : books.groups()) {
            groups.add(SingleOptionDialogInput.OptionEntry.create("g:" + group, Component.text(group), groups.isEmpty()));
        }
        groups.add(SingleOptionDialogInput.OptionEntry.create(NEW_GROUP, Component.text("新しいグループ（下に入力）"),
                groups.isEmpty()));

        Location here = player.getLocation();
        Component body = Component.text("いま立っている場所を共有地点として申請します。\n", NamedTextColor.YELLOW)
                .append(Component.text("場所: " + here.getWorld().getName() + "  " + here.getBlockX() + ", "
                        + here.getBlockY() + ", " + here.getBlockZ() + "\n", NamedTextColor.WHITE))
                .append(Component.text("管理者が確認すると、本に追加されます。", NamedTextColor.GRAY));

        ActionButton submit = playerButton("申請する", NamedTextColor.GREEN, "この内容で申請します", (p, view) -> {
            String choice = text(view, "group");
            String group = choice.startsWith("g:") ? choice.substring(2) : text(view, "newgroup");
            String name = text(view, "name");
            String error = requests.submit(p, group, name, text(view, "comment"));
            if (error != null) {
                Msg.error(p, error);
                openRequestForm(p);
                return;
            }
            Msg.ok(p, "「" + group + "」に「" + name + "」を申請しました。管理者の確認をお待ちください。");
            for (Player admin : Bukkit.getOnlinePlayers()) {
                if (canEdit(admin)) {
                    Msg.info(admin, p.getName() + " さんから共有地点の登録申請があります（スタンドの本の「申請」から確認）。");
                }
            }
            openRequestHub(p);
        });

        show(player, "共有地点の登録申請", List.of(DialogBody.plainMessage(body, 300)),
                List.of(DialogInput.singleOption("group", Component.text("グループ"), groups).width(250).build(),
                        textInput("newgroup", "新しいグループ名", ""),
                        textInput("name", "地点の名前", ""),
                        DialogInput.text("comment", Component.text("コメント（任意）"))
                                .maxLength(Requests.MAX_COMMENT_LENGTH).width(250).build()),
                List.of(submit));
    }

    void openReviewList(Player admin) {
        List<Requests.Request> pending = requests.all();
        if (pending.isEmpty()) {
            Msg.info(admin, "審査待ちの申請はありません。");
            reopenBook(admin);
            return;
        }
        List<ActionButton> buttons = new ArrayList<>();
        for (Requests.Request request : pending.subList(0, Math.min(20, pending.size()))) {
            buttons.add(button(request.name() + "（" + request.group() + "）", NamedTextColor.AQUA,
                    "申請者: " + request.playerName(), (p, view) -> openReview(p, request.id())));
        }
        show(admin, "登録申請 " + pending.size() + " 件",
                List.of(DialogBody.plainMessage(Component.text("確認する申請を選んでください。", NamedTextColor.YELLOW))),
                List.of(), buttons);
    }

    void openReview(Player admin, String requestId) {
        Requests.Request request = requests.get(requestId);
        if (request == null) {
            Msg.error(admin, "この申請はすでに処理されています。");
            openReviewList(admin);
            return;
        }
        Location location = request.location();
        Component body = Component.text("申請者: ", NamedTextColor.GRAY)
                .append(Component.text(request.playerName() + "\n", NamedTextColor.WHITE))
                .append(Component.text("場所: ", NamedTextColor.GRAY))
                .append(Component.text(location == null || location.getWorld() == null ? "ワールドが見つかりません"
                        : location.getWorld().getName() + "  " + location.getBlockX() + ", " + location.getBlockY()
                        + ", " + location.getBlockZ(), NamedTextColor.WHITE))
                .append(Component.text(request.comment().isBlank() ? "" : "\nコメント: ", NamedTextColor.GRAY))
                .append(Component.text(request.comment(), NamedTextColor.WHITE));

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button("承認して追加", NamedTextColor.GREEN, "入力したグループと名前で本に追加", (p, view) -> {
            if (location == null || location.getWorld() == null) {
                Msg.error(p, "申請の場所のワールドが見つかりません。");
                openReview(p, requestId);
                return;
            }
            String group = text(view, "group");
            String name = text(view, "name");
            String error = books.addPoint(group, name, location, request.playerName());
            if (error != null) {
                Msg.error(p, error);
                openReview(p, requestId);
                return;
            }
            requests.remove(requestId);
            Msg.ok(p, "「" + group + "」に「" + name + "」を追加しました。");
            notifyRequester(request, requester -> Msg.ok(requester, "申請した「" + name + "」が共有テレポートに追加されました。"));
            openReviewList(p);
        }));
        buttons.add(button("テレポートして確認", NamedTextColor.AQUA, "申請の場所へ移動", (p, view) -> {
            if (location == null || location.getWorld() == null) {
                Msg.error(p, "申請の場所のワールドが見つかりません。");
            } else {
                teleporter.teleport(p, location, request.name() + "（申請）");
            }
        }));
        buttons.add(button("却下", NamedTextColor.RED, "この申請を取り下げます", (p, view) ->
                confirm(p, "「" + request.name() + "」の申請を却下しますか？", () -> {
                    requests.remove(requestId);
                    Msg.warn(p, "「" + request.name() + "」の申請を却下しました。");
                    notifyRequester(request, requester -> Msg.warn(requester, "申請した「" + request.name() + "」は見送られました。"));
                    openReviewList(p);
                }, () -> openReview(p, requestId))));
        buttons.add(button("一覧に戻る", NamedTextColor.WHITE, "申請の一覧へ", (p, view) -> openReviewList(p)));

        show(admin, "申請の確認", List.of(DialogBody.plainMessage(body, 300)),
                List.of(textInput("group", "グループ", request.group()), textInput("name", "地点の名前", request.name())),
                buttons);
    }

    /** Tells the requester the outcome if they are online. */
    private static void notifyRequester(Requests.Request request, java.util.function.Consumer<Player> message) {
        Player requester = Bukkit.getPlayer(request.playerId());
        if (requester != null) {
            message.accept(requester);
        }
    }

    /** A button any player may press (the request form). */
    private ActionButton playerButton(String label, NamedTextColor color, String tooltip, ButtonAction action) {
        return ActionButton.builder(Component.text(label, color))
                .tooltip(Component.text(tooltip))
                .width(150)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        action.run(player, view);
                    }
                }, BUTTON_OPTIONS))
                .build();
    }

    // ---- Guide

    Component guideLink() {
        return Component.text("・説明書", NamedTextColor.DARK_PURPLE)
                .hoverEvent(HoverEvent.showText(Component.text("地点の登録方法", NamedTextColor.YELLOW)))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player player && canEdit(player)) {
                        openGuide(player);
                    }
                }, options -> options.uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(30))));
    }

    void openGuide(Player player) {
        Component guide = Component.text()
                .append(heading("地点を登録する"))
                .append(line("1. 登録したい場所に立つ"))
                .append(line("2. 目次のグループ名の横の " + EDIT_ICON + " を押す"))
                .append(line("3. 「追加する地点の名前」を入力して「現在地を地点に追加」"))
                .append(heading("\n新しいグループを作る"))
                .append(line("登録したい場所に立って、次のコマンドを実行します。"))
                .append(command("/stp admin point add <グループ> <名前>"))
                .append(heading("\n地点を直す"))
                .append(line("地点名の横の " + EDIT_ICON + " から、名前・グループの変更、"))
                .append(line("位置の変更、並び替え、削除ができます。"))
                .append(heading("\nそのほかのコマンド"))
                .append(command("/stp admin stand")).append(line("　共有テレポート台をもらう"))
                .append(command("/stp admin book [グループ]")).append(line("　配布用の本をもらう"))
                .append(command("/stp admin point list")).append(line("　共有地点の一覧"))
                .append(command("/stp admin world")).append(line("　ワールドごとの許可・禁止"))
                .build();

        ActionButton back = backButton();
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("説明書: 地点の登録方法", NamedTextColor.GOLD))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(guide, 320)))
                        .build())
                .type(DialogType.notice(back)));
        player.showDialog(dialog);
    }

    private static Component heading(String text) {
        return Component.text(text + "\n", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true);
    }

    private static Component line(String text) {
        return Component.text(text + "\n", NamedTextColor.YELLOW);
    }

    private static Component command(String text) {
        return Component.text(text + "\n", NamedTextColor.AQUA);
    }

    // ---- Dialog helpers

    @FunctionalInterface
    private interface ButtonAction {
        void run(Player player, DialogResponseView view);
    }

    private ActionButton button(String label, NamedTextColor color, String tooltip, ButtonAction action) {
        return ActionButton.builder(Component.text(label, color))
                .tooltip(Component.text(tooltip))
                .width(150)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player && canEdit(player)) {
                        action.run(player, view);
                    }
                }, BUTTON_OPTIONS))
                .build();
    }

    private static DialogInput textInput(String key, String label, String initial) {
        return DialogInput.text(key, Component.text(label))
                .initial(initial)
                .maxLength(Simpleteleport.MAX_NAME_LENGTH)
                .width(250)
                .build();
    }

    private void show(Player player, String title, List<DialogBody> body, List<DialogInput> inputs,
                      List<ActionButton> buttons) {
        ActionButton back = backButton();
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(title, NamedTextColor.GOLD))
                        .canCloseWithEscape(true)
                        .body(body)
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(buttons).columns(2).exitAction(back).build()));
        player.showDialog(dialog);
    }

    private ActionButton backButton() {
        return ActionButton.builder(Component.text("本に戻る"))
                .width(150)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        reopenBook(p);
                    }
                }, BUTTON_OPTIONS))
                .build();
    }

    private void confirm(Player player, String question, Runnable yes, Runnable no) {
        ActionButton yesButton = button("はい、削除する", NamedTextColor.RED, "元に戻せません", (p, view) -> yes.run());
        ActionButton noButton = button("やめる", NamedTextColor.WHITE, "編集画面に戻る", (p, view) -> no.run());
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("確認", NamedTextColor.RED))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(question))))
                        .build())
                .type(DialogType.confirmation(yesButton, noButton)));
        player.showDialog(dialog);
    }

    /** Reports the result; on success returns to the book, on error reopens the dialog to try again. */
    private void finish(Player player, String error, String success, Runnable retry) {
        if (error != null) {
            Msg.error(player, error);
            retry.run();
            return;
        }
        if (success != null) {
            Msg.ok(player, success);
            reopenBook(player);
        } else {
            retry.run();
        }
    }

    private void reopenBook(Player player) {
        // Next tick, so the book opens after the client has closed the dialog.
        Bukkit.getScheduler().runTask(plugin, () -> {
            var book = books.createIndexBook(canEdit(player), !canEdit(player));
            if (book != null && player.isOnline()) {
                player.openBook(book);
            }
        });
    }

    private static String text(DialogResponseView view, String key) {
        String value = view.getText(key);
        return value == null ? "" : value.trim();
    }
}
