package pt.ricardo.pulsowatch;

import android.app.Dialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Every action a gesture can run, grouped for the picker, with guided settings instead of free text. */
final class ActionCatalog {
    enum Setting { NONE, TEXT, CHOICE, NUMBER, PADEL, VIBRATION, PROFILE, HANDS, MACRO }

    record Kind(String key, String group, String name, String description, Setting setting,
                String[] values, String[] labels, String hint) {
        Kind(String key, String group, String name, String description, Setting setting) {
            this(key, group, name, description, setting, null, null, null);
        }
    }

    static final String[] GROUPS = {"Padel", "Telemóvel", "Relógio", "Perfis", "Ligações e automação"};

    static final List<Kind> KINDS = List.of(
            new Kind("padel", "Padel", "Marcador de padel", "Marca pontos no Marcador Padel deste telemóvel. O relógio não vibra nem mexe os ponteiros.", Setting.PADEL),
            new Kind("media", "Telemóvel", "Música", "Controla o que está a tocar.", Setting.CHOICE,
                    new String[]{"toggle", "next", "previous"}, new String[]{"Reproduzir ou pausar", "Faixa seguinte", "Faixa anterior"}, null),
            new Kind("ring", "Telemóvel", "Encontrar telemóvel", "Toca o alarme do telemóvel durante 8 segundos. Repete para parar.", Setting.NONE),
            new Kind("dnd", "Telemóvel", "Não incomodar", "Liga ou desliga o modo Não incomodar.", Setting.NONE),
            new Kind("torch", "Telemóvel", "Lanterna", "Acende ou apaga a lanterna.", Setting.NONE),
            new Kind("alarm_stop", "Telemóvel", "Parar alarme", "Para o alarme do telemóvel que está a tocar, com o botão do próprio relógio de alarmes. Precisa do acesso às notificações.", Setting.NONE),
            new Kind("alarm_snooze", "Telemóvel", "Adiar alarme", "Adia o alarme do telemóvel que está a tocar. Precisa do acesso às notificações.", Setting.NONE),
            new Kind("decline_call", "Telemóvel", "Recusar chamada", "Termina a chamada que está a tocar; uma chamada em curso nunca. Se escreveres uma mensagem, vai por SMS a quem ligou.", Setting.TEXT, null, null,
                    "Mensagem opcional por SMS, por exemplo: Agora não posso, ligo-te depois."),
            new Kind("camera", "Telemóvel", "Câmara", "Tira uma foto com o temporizador de 5 segundos da Pixel Camera. Ativa «Kronaby: foto pelo relógio» nas definições de acessibilidade para o disparo automático.", Setting.NONE),
            new Kind("watch_vibrate", "Relógio", "Vibrar", "O relógio vibra com o padrão que escolheres.", Setting.VIBRATION),
            new Kind("watch_hands", "Relógio", "Apontar ponteiros", "Põe os ponteiros numa posição durante uns segundos.", Setting.HANDS),
            new Kind("watch_battery", "Relógio", "Bateria do telemóvel", "Os ponteiros mostram a bateria durante 8 segundos: 12 h é vazio, 10 h é cheio.", Setting.NONE),
            new Kind("morse_time", "Relógio", "Hora em Morse", "O relógio vibra a hora em código Morse: quatro algarismos, ponto curto e traço longo. Repetir para.", Setting.CHOICE,
                    new String[]{"150", "100", "220"}, new String[]{"Normal", "Rápido", "Lento"}, null),
            new Kind("stopwatch", "Relógio", "Cronómetro", "Arranca logo. Enquanto conta, os botões servem o cronómetro; o mesmo gesto para e mostra o tempo. Horas = minutos, minutos = segundos.", Setting.NONE),
            new Kind("timer", "Relógio", "Temporizador", "Os ponteiros vão às 12 e acertas os minutos no relógio. A coroa arranca; o último minuto conta nos ponteiros de 5 em 5 segundos. No fim vibra três vezes. Repetir cancela.", Setting.NONE),
            new Kind("dice", "Relógio", "Dado", "Os dois ponteiros apontam o resultado. Durante 30 s, um toque em qualquer botão lança outra vez.", Setting.CHOICE,
                    new String[]{"6", "2", "4", "8", "10", "12"}, new String[]{"6 faces", "Moeda", "4 faces", "8 faces", "10 faces", "12 faces"}, null),
            new Kind("tally", "Relógio", "Contador", "Conta nos ponteiros: horas = grupos de 60, minutos = unidades. Durante 30 s, os botões somam e tiram.", Setting.CHOICE,
                    new String[]{"+1", "-1", "+10", "0", "mostrar"}, new String[]{"Somar 1", "Tirar 1", "Somar 10", "Pôr a zero", "Só mostrar"}, null),
            new Kind("profile", "Perfis", "Mudar de perfil", "O relógio vibra tantas vezes quanto a posição do perfil na lista.", Setting.PROFILE),
            new Kind("macro", "Perfis", "Macro", "Várias ações seguidas num só gesto, com uma pausa entre elas.", Setting.MACRO),
            new Kind("http", "Ligações e automação", "Pedido HTTP", "Chama um endereço. HTTP simples só para endereços locais.", Setting.TEXT, null, null,
                    "Um URL para GET. Para outro método: MÉTODO URL na primeira linha, Authorization: … na segunda, JSON nas seguintes."),
            new Kind("home", "Ligações e automação", "Home Assistant", "Chama um serviço do Home Assistant.", Setting.TEXT, null, null,
                    "Linha 1: https://…/api/services/domínio/serviço\nLinha 2: token de acesso\nLinha 3: corpo JSON"),
            new Kind("mqtt", "Ligações e automação", "MQTT", "Publica uma mensagem num tópico.", Setting.TEXT, null, null,
                    "Linha 1: mqtts://servidor:porta/tópico\nLinhas seguintes: a mensagem"),
            new Kind("ifttt", "Ligações e automação", "IFTTT", "Dispara um webhook do IFTTT.", Setting.TEXT, null, null,
                    "Linha 1: URL HTTPS do webhook\nLinha 2 (opcional): JSON"),
            new Kind("intent", "Ligações e automação", "Tasker e outras apps", "Envia uma mensagem Android com os extras button e gesture.", Setting.TEXT, null, null,
                    "Nome da ação Android e, opcionalmente, o pacote de destino separado por espaço"),
            new Kind("slide", "Ligações e automação", "Apresentação", "Avança ou recua diapositivos numa app recetora.", Setting.TEXT, null, null,
                    "next ou previous, seguido do pacote da app recetora"));

    private ActionCatalog() { }

    /** Section titles for the presses a function takes while it holds the watch buttons. */
    static final java.util.Map<String, String> MODE_TITLES = java.util.Map.of(
            "timer", "Ao acertar os minutos",
            "stopwatch", "Enquanto o cronómetro está ativo",
            "tally", "Depois de contar",
            "dice", "Depois de lançar");

    /** Each row: gesture, which control and press, what it does. */
    static final java.util.Map<String, String[][]> MODE_PRESSES = java.util.Map.of(
            "timer", new String[][]{
                    {"1", "Botão de cima, toque", "Soma 1 minuto"},
                    {"3", "Botão de cima, duplo toque", "Soma 5 minutos"},
                    {"1", "Botão de baixo, toque", "Tira 1 minuto"},
                    {"3", "Botão de baixo, duplo toque", "Tira 5 minutos"},
                    {"1", "Coroa, toque", "Arranca; os ponteiros voltam às horas"},
                    {"2", "Coroa, pressão longa", "Sai sem arrancar"}},
            "stopwatch", new String[][]{
                    {"1", "Botão de cima, toque", "Pausa ou continua"},
                    {"1", "Botão de baixo, toque", "Volta a zero"},
                    {"1", "Coroa, toque", "Mostra o tempo outra vez"},
                    {"2", "Coroa, pressão longa", "Sai e apaga o tempo"}},
            "tally", new String[][]{
                    {"1", "Botão de cima, toque", "Soma 1"},
                    {"3", "Botão de cima, duplo toque", "Soma 10"},
                    {"1", "Botão de baixo, toque", "Tira 1"},
                    {"3", "Botão de baixo, duplo toque", "Tira 10"},
                    {"2", "Botão de baixo, pressão longa", "Põe a zero"},
                    {"2", "Coroa, pressão longa", "Sai"}},
            "dice", new String[][]{
                    {"1", "Qualquer botão, toque", "Lança outra vez"},
                    {"2", "Coroa, pressão longa", "Sai"}});

    static final java.util.Map<String, String> MODE_NOTES = java.util.Map.of(
            "timer", "Começa no zero, às 12; abaixo de zero não tira mais. Os dois ponteiros apontam os minutos, até 60. "
                    + "Com o temporizador a contar, os ponteiros mostram as horas; no último minuto contam de 5 em 5 segundos até às 12 e aí vibra três vezes. "
                    + "Sem toques durante " + WatchTools.ADJUST_SECONDS + " s no acerto, voltam às horas.",
            "stopwatch", "O gesto do cronómetro para-o e mostra o tempo. Enquanto conta, os botões servem só o cronómetro; em pausa, devolve-os ao fim de "
                    + WatchTools.PAUSED_SECONDS + " s sem toques.",
            "tally", "Durante " + WatchTools.ADJUST_SECONDS + " s depois de cada toque, os botões servem o contador; depois voltam às tuas ações.",
            "dice", "Durante " + WatchTools.ADJUST_SECONDS + " s depois de cada lançamento, os botões servem o dado; depois voltam às tuas ações.");

    /** The picker's icon and its 3–5 word line for each action; the full description waits for the next step. */
    /** The icon of one configured action: like {@link #icon(String)}, but music says which way it skips. */
    static SettingsUi.Icon icon(Profiles.Action action) {
        if (action.type().equals("media")) {
            if ("next".equals(action.value())) return SettingsUi.Icon.SKIP_NEXT;
            if ("previous".equals(action.value())) return SettingsUi.Icon.SKIP_PREVIOUS;
        }
        return icon(action.type());
    }

    static SettingsUi.Icon icon(String key) {
        return switch (key) {
            case "padel" -> SettingsUi.Icon.PADEL;
            case "media" -> SettingsUi.Icon.MUSIC;
            case "ring" -> SettingsUi.Icon.PHONE_RING;
            case "dnd" -> SettingsUi.Icon.DND;
            case "torch" -> SettingsUi.Icon.TORCH;
            case "camera" -> SettingsUi.Icon.CAMERA;
            case "alarm_stop" -> SettingsUi.Icon.BELL;
            case "alarm_snooze" -> SettingsUi.Icon.TIMER;
            case "decline_call" -> SettingsUi.Icon.PHONE_RING;
            case "morse_time" -> SettingsUi.Icon.VIBRATION;
            case "macro" -> SettingsUi.Icon.AUTOMATION;
            case "watch_vibrate" -> SettingsUi.Icon.VIBRATION;
            case "watch_hands" -> SettingsUi.Icon.HANDS;
            case "watch_battery" -> SettingsUi.Icon.BATTERY;
            case "stopwatch" -> SettingsUi.Icon.STOPWATCH;
            case "timer" -> SettingsUi.Icon.TIMER;
            case "dice" -> SettingsUi.Icon.DICE;
            case "tally" -> SettingsUi.Icon.TALLY;
            case "profile" -> SettingsUi.Icon.SWAP;
            case "http" -> SettingsUi.Icon.GLOBE;
            case "home" -> SettingsUi.Icon.HOME;
            case "mqtt" -> SettingsUi.Icon.BROADCAST;
            case "ifttt" -> SettingsUi.Icon.LINK;
            case "intent" -> SettingsUi.Icon.APPS;
            case "slide" -> SettingsUi.Icon.SLIDES;
            default -> SettingsUi.Icon.AUTOMATION;
        };
    }

    static String brief(String key) {
        return switch (key) {
            case "padel" -> "Marca pontos no marcador";
            case "media" -> "Reproduzir, pausar, saltar";
            case "ring" -> "Toca o alarme do telemóvel";
            case "dnd" -> "Liga ou desliga";
            case "torch" -> "Acende ou apaga";
            case "camera" -> "Abre a câmara";
            case "alarm_stop" -> "Para o alarme a tocar";
            case "alarm_snooze" -> "Adia o alarme a tocar";
            case "decline_call" -> "Termina a chamada a tocar";
            case "morse_time" -> "A hora em vibrações";
            case "macro" -> "Várias ações seguidas";
            case "watch_vibrate" -> "Padrão à tua escolha";
            case "watch_hands" -> "Ponteiros numa posição";
            case "watch_battery" -> "Bateria nos ponteiros";
            case "stopwatch" -> "Conta o tempo nos ponteiros";
            case "timer" -> "Contagem decrescente";
            case "dice" -> "Resultado nos ponteiros";
            case "tally" -> "Conta nos ponteiros";
            case "profile" -> "Passa a outro perfil";
            case "http" -> "Chama um endereço";
            case "home" -> "Chama um serviço";
            case "mqtt" -> "Publica num tópico";
            case "ifttt" -> "Dispara um webhook";
            case "intent" -> "Mensagem para o Tasker";
            case "slide" -> "Avança ou recua diapositivos";
            default -> "";
        };
    }

    /** The action's name for messages, e.g. «Temporizador». */
    static String name(String key) {
        Kind kind = key == null ? null : kind(key);
        return kind == null ? String.valueOf(key) : kind.name();
    }

    static Kind kind(String key) {
        for (Kind kind : KINDS) if (kind.key().equals(key)) return kind;
        return null;
    }

    /** Short description of what an assigned action will do, for the gesture list. */
    static String describe(Profiles.Action action) {
        Kind kind = kind(action.type());
        if (kind == null) return action.type();
        String value = action.value() == null ? "" : action.value().trim();
        return switch (kind.setting()) {
            case CHOICE -> {
                for (int i = 0; i < kind.values().length; i++) if (kind.values()[i].equals(value)) yield kind.name() + ", " + kind.labels()[i].toLowerCase(java.util.Locale.ROOT);
                yield kind.name();
            }
            case PADEL -> {
                try {
                    String command = PadelScore.config(value)[0];
                    for (int i = 0; i < PadelScore.COMMANDS.length; i++) if (PadelScore.COMMANDS[i].equals(command)) yield PadelScore.COMMAND_NAMES[i];
                } catch (IllegalArgumentException invalid) {
                    // Described by the action's name below.
                }
                yield kind.name();
            }
            case VIBRATION -> "Vibrar, " + Vibration.describe(value).toLowerCase(java.util.Locale.ROOT);
            case PROFILE -> value.isEmpty() ? "Passar ao perfil seguinte" : "Ativar perfil " + value;
            case MACRO -> Macro.read(value).describe();
            case NUMBER -> value.isEmpty() ? kind.name() : kind.name() + ", " + WatchTools.formatDuration(Math.max(0, WatchTools.duration(value)));
            default -> kind.name();
        };
    }

    /**
     * Whether a label is one the app wrote itself: the description, or the short name of one of the action's choices
     * (as in the built-in profiles: «Faixa seguinte», «Ponto para nós»). Only other labels were typed by the person
     * and survive a change of the action's setting.
     */
    static boolean generatedLabel(Profiles.Action action) {
        String label = action.label() == null ? "" : action.label().trim();
        Kind kind = kind(action.type());
        if (label.isEmpty() || kind == null) return true;
        if (label.equals(describe(new Profiles.Action(action.type(), action.value(), ""))) || label.equals(kind.name())
                || label.startsWith(kind.name() + ",")) return true;
        return shortName(kind, label);
    }

    /**
     * Repairs a built-in short name (a choice or padel command name) that no longer matches the action's setting:
     * the editor used to keep it as if the person had typed it. Any other label is left alone.
     */
    static Profiles.Action relabel(Profiles.Action action) {
        Kind kind = kind(action.type());
        String label = action.label() == null ? "" : action.label().trim();
        if (kind == null || !shortName(kind, label)) return action;
        String value = action.value() == null ? "" : action.value().trim();
        String described = describe(new Profiles.Action(action.type(), action.value(), ""));
        if (kind.setting() == Setting.CHOICE) {
            for (int i = 0; i < kind.values().length; i++) {
                if (kind.values()[i].equals(value) && kind.labels()[i].equals(label)) return action;
            }
        } else if (described.equals(label)) {
            return action;
        }
        return new Profiles.Action(action.type(), action.value(), described);
    }

    private static boolean shortName(Kind kind, String label) {
        if (kind.labels() != null && java.util.Arrays.asList(kind.labels()).contains(label)) return true;
        return kind.setting() == Setting.PADEL && java.util.Arrays.asList(PadelScore.COMMAND_NAMES).contains(label);
    }

    /** Checks a setting before saving; null when it is fine. */
    static String problem(String key, String config, List<String> profiles) {
        try {
            return switch (key) {
                case "watch_vibrate" -> Vibration.valid(config) ? null : "Esta vibração não é válida.";
                case "watch_hands" -> WatchTools.handsConfig(config) == null ? "Escolhe posições de 0 a 59." : null;
                case "timer" -> config.isEmpty() || WatchTools.duration(config) >= 5 && WatchTools.duration(config) <= 3600 ? null : "Usa de 5 s a 60 min, por exemplo 90, 1:30 ou 5m.";
                case "padel" -> { PadelScore.config(config); yield null; }
                case "profile" -> config.isEmpty() || profiles.stream().anyMatch(p -> p.equalsIgnoreCase(config)) ? null : "Esse perfil já não existe.";
                case "http", "home", "mqtt", "ifttt", "intent", "slide" -> config.isEmpty() ? "Preenche a configuração." : null;
                case "macro" -> Macro.read(config).steps().isEmpty() ? "Junta pelo menos um passo." : null;
                default -> null;
            };
        } catch (IllegalArgumentException error) {
            return error.getMessage();
        }
    }

    /** What the sheet reports back. */
    interface Result {
        void save(Profiles.Action action);
        void remove();
        /** Runs the action once as configured, without saving it; null when the sheet offers no test. */
        default java.util.function.Function<Profiles.Action, String> tester() { return null; }
    }

    /** The picker sheet for one gesture of one button. */
    static final class Sheet {
        private final PulseUi ui;
        private final String title;
        private final int gesture;
        private final Profiles.Action current;
        private final List<String> profiles;
        /** In a padel profile the gesture only takes padel commands, so the list of actions is skipped. */
        private boolean padelOnly;
        private final Result result;
        private final LinearLayout body;
        private final Dialog dialog;
        private final SettingsUi pickerUi;

        Sheet(PulseUi ui, String title, int gesture, Profiles.Action current, List<String> profiles, Result result) {
            this.ui = ui;
            this.title = title;
            this.gesture = gesture;
            this.current = current;
            this.profiles = profiles;
            this.result = result;
            body = ui.column();
            dialog = ui.sheet(body);
            pickerUi = new SettingsUi(ui);
        }

        Sheet padelOnly() {
            padelOnly = true;
            return this;
        }

        void show() {
            if (padelOnly) configure(kind("padel"), current);
            else if (current != null && kind(current.type()) != null) configure(kind(current.type()), current);
            else catalogue();
            dialog.show();
        }

        /** Opens straight on the list of actions, to swap the gesture's action for another or free it. */
        void showCatalogue() {
            if (padelOnly) {
                show();
                return;
            }
            catalogue();
            dialog.show();
        }

        private void header(String subtitle) {
            header(subtitle, null);
        }

        private void header(String subtitle, String description) {
            body.removeAllViews();
            android.view.Window window = dialog.getWindow();
            if (window != null) window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            LinearLayout top = ui.row();
            WatchView.GestureMark mark = new WatchView.GestureMark(ui.context, gesture, PulseUi.BRASS);
            top.addView(mark, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(24)));
            LinearLayout words = ui.column();
            ui.full(words, ui.text(title, 13, PulseUi.SLATE, false));
            TextView heading = ui.display(subtitle, 24, PulseUi.INK);
            heading.setAccessibilityHeading(true);
            ui.full(words, heading);
            if (description != null) {
                TextView detail = ui.text(description, 14, PulseUi.SLATE, false);
                detail.setPadding(0, ui.dp(4), 0, 0);
                ui.full(words, detail);
            }
            ui.weight(top, words);
            top.setGravity(android.view.Gravity.TOP);
            mark.setLayoutParams(markPosition());
            ui.full(body, top);
        }

        private void catalogue() {
            header(current == null ? "Escolhe uma ação" : "Trocar a ação");
            for (String group : GROUPS) {
                ui.section(body, group);
                LinearLayout list = ui.group();
                for (Kind kind : KINDS) {
                    if (!kind.group().equals(group)) continue;
                    boolean chosen = current != null && current.type().equals(kind.key());
                    pickerUi.iconItem(list, icon(kind.key()), kind.name(), brief(kind.key()), chosen, () -> configure(kind, current));
                }
                ui.full(body, list);
            }
            ui.gap(body, 18);
            if (current != null) {
                ui.full(body, removeButton());
                ui.gap(body, 8);
            }
            ui.full(body, ui.secondary("Cancelar", dialog::dismiss));
        }

        private void configure(Kind kind, Profiles.Action existing) {
            header(kind.name(), kind.description());
            String initial = existing != null && existing.type().equals(kind.key()) ? existing.value() : defaultValue(kind);
            String[] value = {initial == null ? "" : initial};
            TextView error = ui.text("", 13, PulseUi.ALERT, false);
            error.setVisibility(View.GONE);

            switch (kind.setting()) {
                case CHOICE -> choices(kind.values(), kind.labels(), value);
                case NUMBER -> numberChoices(kind, value);
                case PADEL -> padel(value);
                case VIBRATION -> vibration(value);
                case PROFILE -> profile(value);
                case HANDS -> hands(value);
                case MACRO -> macro(value);
                case TEXT -> text(kind, value);
                case NONE -> { }
            }

            if (HandsDemo.shows(kind.key())) {
                ui.section(body, "No relógio");
                LinearLayout stage = ui.group();
                stage.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(12));
                stage.addView(new HandsDemo(ui.context, kind.key(), () -> value[0]));
                ui.full(body, stage);
            }
            if (MODE_PRESSES.containsKey(kind.key())) modePresses(kind.key());

            boolean same = existing != null && existing.type().equals(kind.key());
            // A name typed in older versions survives; otherwise the action describes itself.
            String kept = same && !generatedLabel(existing) ? existing.label() : "";
            ui.gap(body, 8);
            ui.full(body, error);
            ui.gap(body, 16);

            Runnable save = () -> {
                if (padelOnly && value[0].trim().startsWith(FREE)) {
                    dialog.dismiss();
                    if (current != null) result.remove();
                    return;
                }
                String config = value[0].trim();
                String problem = problem(kind.key(), config, profiles);
                if (problem != null) {
                    error.setText(problem);
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                String name = kept.strip();
                if (name.length() > 80) name = name.substring(0, 80);
                Profiles.Action action = new Profiles.Action(kind.key(), config, name.isEmpty() ? describe(new Profiles.Action(kind.key(), config, "")) : name);
                dialog.dismiss();
                result.save(action);
            };
            java.util.function.Function<Profiles.Action, String> tester = result.tester();
            if (tester != null && !kind.key().equals("padel")) {
                TextView tested = ui.text("", 13, PulseUi.SLATE, false);
                tested.setVisibility(View.GONE);
                tested.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                ui.full(body, ui.secondary("Experimentar", () -> {
                    String config = value[0].trim();
                    String problem = problem(kind.key(), config, profiles);
                    tested.setText(problem != null ? problem
                            : tester.apply(new Profiles.Action(kind.key(), config, describe(new Profiles.Action(kind.key(), config, "")))));
                    tested.setVisibility(View.VISIBLE);
                }));
                ui.gap(body, 6);
                ui.full(body, tested);
                ui.gap(body, 10);
            }
            LinearLayout actions = ui.row();
            ui.weight(actions, ui.secondary("Cancelar", dialog::dismiss));
            ui.space(actions, 8);
            ui.weight(actions, ui.primary("Guardar", save));
            ui.full(body, actions);
        }

        /** What each press does while the function holds the watch buttons. */
        private void modePresses(String key) {
            ui.section(body, MODE_TITLES.get(key));
            LinearLayout list = ui.group();
            for (String[] row : MODE_PRESSES.get(key)) {
                LinearLayout line = ui.row();
                line.setMinimumHeight(ui.dp(60));
                line.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
                WatchView.GestureMark mark = new WatchView.GestureMark(ui.context, Integer.parseInt(row[0]), PulseUi.BRASS);
                line.addView(mark, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(24)));
                LinearLayout words = ui.column();
                ui.full(words, ui.text(row[1], 13, PulseUi.SLATE, false));
                ui.full(words, ui.text(row[2], 16, PulseUi.INK, false));
                ui.weight(line, words);
                line.setContentDescription(row[1] + ": " + row[2]);
                line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                ui.full(list, line);
            }
            ui.full(body, list);
            ui.gap(body, 8);
            ui.full(body, ui.text(MODE_NOTES.get(key), 13, PulseUi.SLATE, false));
        }

        private LinearLayout.LayoutParams markPosition() {
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(ui.dp(52), ui.dp(24));
            position.topMargin = ui.dp(26);
            return position;
        }

        private TextView removeButton() {
            return ui.button("Deixar este gesto livre", PulseUi.ALERT, PulseUi.FOG, () -> {
                dialog.dismiss();
                result.remove();
            });
        }

        private String defaultValue(Kind kind) {
            return switch (kind.setting()) {
                case CHOICE -> kind.values()[0];
                case NUMBER -> "60";
                case PADEL -> "ponto 1";
                case HANDS -> "15 45 8";
                default -> "";
            };
        }

        /** A wrapping set of chips; the chosen one is brass. */
        private void choices(String[] values, String[] labels, String[] value) {
            choices(values, labels, value, null);
        }

        private void choices(String[] values, String[] labels, String[] value, Runnable onChange) {
            ui.gap(body, 14);
            LinearLayout wrap = ui.column();
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                wrap.removeAllViews();
                LinearLayout line = null;
                for (int i = 0; i < values.length; i++) {
                    if (i % 2 == 0) {
                        line = ui.row();
                        ui.full(wrap, line);
                        ui.gap(wrap, 8);
                    }
                    String option = values[i];
                    TextView chip = ui.chip(labels[i], option.equals(value[0]), () -> {
                        value[0] = option;
                        if (onChange != null) onChange.run();
                        redraw[0].run();
                    });
                    ui.weight(line, chip);
                    if (i % 2 == 0) ui.space(line, 8);
                }
                if (values.length % 2 == 1 && line != null) ui.weight(line, new View(ui.context));
            };
            redraw[0].run();
            ui.full(body, wrap);
        }

        private void numberChoices(Kind kind, String[] value) {
            choices(kind.values(), kind.labels(), value);
            EditText custom = input(java.util.Arrays.asList(kind.values()).contains(value[0]) ? "" : value[0], kind.hint());
            custom.addTextChangedListener(new SimpleWatcher(text -> { if (!text.isBlank()) value[0] = text; }));
            ui.full(body, custom);
        }

        private void padel(String[] value) {
            String[] parts;
            try { parts = PadelScore.config(value[0]); } catch (IllegalArgumentException e) { parts = new String[]{"ponto", "1"}; }
            String[] command = {parts[0]};
            String[] slot = {parts[1]};
            ui.section(body, "O que faz");
            LinearLayout commands = ui.column();
            ui.full(body, commands);
            Runnable update = () -> value[0] = command[0] + " " + slot[0];
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                commands.removeAllViews();
                LinearLayout group = ui.group();
                for (int i = 0; i < PadelScore.COMMANDS.length; i++) {
                    String option = PadelScore.COMMANDS[i];
                    boolean chosen = option.equals(command[0]);
                    LinearLayout row = ui.item(group, PadelScore.COMMAND_NAMES[i], padelHint(option), null, () -> {
                        command[0] = option;
                        update.run();
                        redraw[0].run();
                    });
                    if (chosen) {
                        android.widget.ImageView tick = new android.widget.ImageView(ui.context);
                        tick.setImageDrawable(ui.check(PulseUi.PRIMARY, 24));
                        tick.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        row.addView(tick, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
                        row.setContentDescription(row.getContentDescription() + ", escolhido");
                    }
                    row.setSelected(chosen);
                }
                if (padelOnly && current != null) {
                    // In a padel profile this list is the whole choice, so freeing the gesture lives here too.
                    boolean chosen = FREE.equals(command[0]);
                    LinearLayout row = ui.item(group, "Nada", "Deixa este gesto livre", null, () -> {
                        command[0] = FREE;
                        update.run();
                        redraw[0].run();
                    });
                    if (chosen) {
                        android.widget.ImageView tick = new android.widget.ImageView(ui.context);
                        tick.setImageDrawable(ui.check(PulseUi.PRIMARY, 24));
                        tick.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        row.addView(tick, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
                        row.setContentDescription(row.getContentDescription() + ", escolhido");
                    }
                    row.setSelected(chosen);
                }
                ui.full(commands, group);
            };
            redraw[0].run();
            ui.section(body, "Comando no marcador");
            ui.full(body, ui.text("O número que o marcador deu a este relógio em Dispositivos.", 13, PulseUi.SLATE, false));
            String[] slots = {"1", "2", "3", "4"};
            choices(slots, new String[]{"Comando 1", "Comando 2", "Comando 3", "Comando 4"}, slot, update);
        }

        /** The padel list's «Nada» choice: saving it frees the gesture. */
        private static final String FREE = "livre";

        private static String padelHint(String command) {
            return switch (command) {
                case "ponto" -> "Ponto para a tua equipa";
                case "adversario" -> "Ponto para a equipa adversária";
                case "desfazer" -> "Anula o último ponto";
                default -> "Mostra o último resultado nos ponteiros";
            };
        }

        private void vibration(String[] value) {
            ui.section(body, "Vibração");
            ui.full(body, new VibrationPicker(ui, value[0], spec -> value[0] = spec).view());
        }

        private void profile(String[] value) {
            ui.section(body, "Perfil");
            List<String> values = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            values.add("");
            labels.add("O seguinte");
            for (String name : profiles) { values.add(name); labels.add(name); }
            choices(values.toArray(new String[0]), labels.toArray(new String[0]), value);
        }

        /** The macro's steps, each picked with this same sheet, and the pause between them. */
        private void macro(String[] value) {
            Macro start = Macro.read(value[0]);
            List<Profiles.Action> steps = new ArrayList<>(start.steps());
            String[] pause = {Integer.toString(start.pauseMs())};
            ui.section(body, "Passos");
            LinearLayout list = ui.column();
            ui.full(body, list);
            Runnable store = () -> value[0] = new Macro(Integer.parseInt(pause[0]), steps).write();
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                list.removeAllViews();
                LinearLayout group = ui.group();
                for (int i = 0; i < steps.size(); i++) {
                    int index = i;
                    Profiles.Action step = steps.get(i);
                    ui.item(group, (i + 1) + ". " + describe(step), "Toca para retirar", null, () -> {
                        steps.remove(index);
                        store.run();
                        redraw[0].run();
                    });
                }
                if (steps.size() < Macro.MAX_STEPS) {
                    ui.item(group, "Adicionar passo", steps.isEmpty() ? "Ainda sem passos" : null, null, () ->
                            new Sheet(ui, "Passo " + (steps.size() + 1), gesture, null, profiles, new Result() {
                                @Override public void save(Profiles.Action action) {
                                    if ("macro".equals(action.type())) return;
                                    steps.add(action);
                                    store.run();
                                    redraw[0].run();
                                }

                                @Override public void remove() { }
                            }).showCatalogue());
                }
                ui.full(list, group);
            };
            redraw[0].run();
            ui.section(body, "Pausa entre passos");
            choices(new String[]{"0", "1000", "3000", "5000"}, new String[]{"Nenhuma", "1 segundo", "3 segundos", "5 segundos"}, pause, store);
            store.run();
        }

        private void hands(String[] value) {
            int[] marks = WatchTools.handsConfig(value[0]);
            if (marks == null) marks = new int[]{15, 45, 8};
            ui.section(body, "Posições");
            ui.full(body, ui.text("Como os minutos do mostrador: 0 é 12 h, 15 é 3 h, 30 é 6 h, 45 é 9 h.", 13, PulseUi.SLATE, false));
            ui.gap(body, 8);
            EditText hour = input(Integer.toString(marks[0]), "Ponteiro das horas (0 a 59)");
            EditText minute = input(Integer.toString(marks[1]), "Ponteiro dos minutos (0 a 59)");
            EditText seconds = input(Integer.toString(marks[2]), "Durante quantos segundos (1 a 120)");
            for (EditText field : new EditText[]{hour, minute, seconds}) field.setInputType(InputType.TYPE_CLASS_NUMBER);
            ui.full(body, hour);
            ui.gap(body, 6);
            ui.full(body, minute);
            ui.gap(body, 6);
            ui.full(body, seconds);
            Runnable update = () -> value[0] = hour.getText() + " " + minute.getText() + " " + seconds.getText();
            for (EditText field : new EditText[]{hour, minute, seconds}) field.addTextChangedListener(new SimpleWatcher(t -> update.run()));
        }

        private void text(Kind kind, String[] value) {
            ui.section(body, "Configuração");
            ui.full(body, ui.text(kind.hint(), 13, PulseUi.SLATE, false));
            ui.gap(body, 8);
            EditText input = input(value[0], "");
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setMinLines(3);
            input.setGravity(Gravity.TOP | Gravity.START);
            input.addTextChangedListener(new SimpleWatcher(text -> value[0] = text));
            ui.full(body, input);
        }

        private EditText input(String value, String hint) {
            EditText input = new EditText(ui.context);
            input.setText(value);
            input.setHint(hint);
            input.setTextSize(15);
            input.setTextColor(PulseUi.INK);
            input.setHintTextColor(PulseUi.SLATE);
            input.setMinHeight(ui.dp(52));
            input.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
            input.setBackground(ui.shape(PulseUi.SURFACE, 12, PulseUi.OUTLINE));
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setContentDescription(hint);
            return input;
        }
    }

    private static final class SimpleWatcher implements android.text.TextWatcher {
        private final Consumer<String> change;
        SimpleWatcher(Consumer<String> change) { this.change = change; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(android.text.Editable s) { change.accept(s.toString()); }
    }
}
