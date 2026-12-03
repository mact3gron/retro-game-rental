import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.AttributeSet;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import javax.swing.RowFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.Instant;
import java.time.LocalDate;
import java.text.Normalizer;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * Retro Játék Kölcsönző - Java 17+, Swing / REST API / Sanctum.
 * A háttér grafikája egy korábban készített, eredeti retro illusztráció.
 * Semmilyen felhasználói token vagy jelszó nem kerül fájlba.
 */
public final class RetroClient extends JFrame {
    private static final Color BG = new Color(6, 17, 23);
    private static final Color CARD = new Color(12, 34, 42);
    private static final Color SIDEBAR = new Color(10, 28, 35);
    private static final Color FIELD = new Color(7, 23, 30);
    private static final Color LINE = new Color(36, 93, 91);
    private static final Color GREEN = new Color(65, 244, 179);
    private static final Color GREEN2 = new Color(14, 136, 109);
    private static final Color GOLD = new Color(255, 201, 110);
    private static final Color ROSE = new Color(240, 113, 130);
    private static final Color INFO_BLUE = new Color(139, 192, 220);
    private static final Color NEUTRAL = new Color(19, 63, 70);
    private static final Color WHITE = new Color(231, 250, 244);
    private static final Color MUTED = new Color(149, 190, 185);
    private static final String APP_VERSION = "2.4.1";
    private static final String DEFAULT_API = "http://127.0.0.1:8001/api";
    private static final String PREF_API = "retro_arcade_api_v31";
    private static final Preferences PREFS = Preferences.userNodeForPackage(RetroClient.class);
    private static final String PREF_TIMEZONE = "retro_arcade_display_timezone_v24";
    // A Laravel backend alapértelmezett időzónája UTC. A zóna nélküli időbélyegeket ehhez igazítjuk.
    private static final ZoneId SOURCE_TIMEZONE = ZoneId.of("UTC");
    private static final ZoneId DEFAULT_TIMEZONE = ZoneId.of("Europe/Budapest");
    private static volatile ZoneId displayTimezone = readDisplayTimezone();
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd.  HH:mm");
    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd.  HH:mm:ss");
    private static final Font UI_FONT = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font BOLD = new Font("Segoe UI", Font.BOLD, 14);

    private final Api api;
    private static Image brandIcon;
    private final CardLayout centerCards = new CardLayout();
    private final JPanel centerScreens = new JPanel(centerCards);
    private final JPanel adminWorkspace = new JPanel(new BorderLayout());
    private JPanel sidebarOptions;
    private JScrollPane topBarScroll;
    private final JPanel adminTopMenu = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 3));
    private final Map<String, List<NavButton>> navigationButtons = new HashMap<>();
    private String activeMenuKey = "games";
    private final NeonButton openGameButton = new NeonButton("▤  JÁTÉK ADATLAPJA", false);
    // A kritikus admin műveletek MINDIG láthatók a játékkatalógusban.
    private final JPanel adminQuickActions = new JPanel(new GridLayout(1, 6, 6, 0));
    private JPanel adminQuickBlock;
    private final NeonButton catalogEdit = new NeonButton("SZERKESZTÉS", true);
    private final NeonButton catalogActive = new NeonButton("AKTIVÁLÁS / INAKTIVÁLÁS", false);
    private final NeonButton catalogNew = new NeonButton("ÚJ JÁTÉK", false);
    private final NeonButton catalogWithdraw = new NeonButton("JÁTÉK KIVONÁSA", false);
    private final NeonButton catalogDelete = new NeonButton("VÉGLEGES TÖRLÉS", false).dangerStyle();
    private final NeonButton catalogRefresh = new NeonButton("FRISSÍTÉS", false);


    private final DefaultTableModel inboxModel = new DefaultTableModel(
            new Object[]{"BESZÉLGETÉSEK"}, 0) {
        @Override public boolean isCellEditable(int row, int col) { return false; }
    };
    private final JTable inboxTable = new JTable(inboxModel);
    private final JLabel inboxCount = label("0 ÜZENET", GREEN, BOLD);
    private final JLabel inboxSender = label("Válassz ki egy üzenetet", WHITE, new Font("Segoe UI", Font.BOLD, 19));
    private final JLabel inboxDate = label("", MUTED, UI_FONT);
    private final JLabel inboxDirection = label("", GOLD, BOLD);
    private final JTextArea inboxBody = textArea(13);
    private final JTextArea inboxReply = textArea(4);
    private final NeonButton inboxSend = new NeonButton("➤  VÁLASZ KÜLDÉSE", true);
    private final NeonButton inboxArchive = new NeonButton("▣  ARCHIVÁLÁS", false);
    private final JCheckBox inboxArchived = new JCheckBox("ARCHIVÁLT ÜZENETEK");
    private List<Map<String, Object>> inboxRows = Collections.emptyList();
    private TableRowSorter<DefaultTableModel> inboxSorter;
    private final JTextField inboxSearch = input(17);
    private long inboxUserFilter = 0;
    private final Set<String> markingRead = new HashSet<>();
    private final JTextField search = input(23);
    // A szűrés és rendezés a teljes Laravel adatbázison, szerveroldalon történik.
    private final JTextField catalogGenre = input(12);
    private final JTextField catalogPlatform = input(12);
    private final JTextField catalogPublisher = input(12);
    private final JTextField catalogYear = input(7);
    private final JTextField catalogYearTo = input(7);
    private final JComboBox<String> catalogStatus = new JComboBox<>(new String[]{
        "Összes állapot", "Foglalható", "Lefoglalva", "Kikölcsönözve", "Inaktív"
    });
    private String catalogSortKey = "title";
    private String catalogSortDirection = "asc";
    private boolean catalogFiltersResetting = false;
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID", "JÁTÉK CÍME", "MŰFAJ", "PLATFORM", "ÉV", "ÁLLAPOT", " "}, 0) {
        @Override public boolean isCellEditable(int row, int col) { return false; }
    };
    private final JTable table = new JTable(tableModel) {
        @Override public Component prepareRenderer(javax.swing.table.TableCellRenderer renderer, int row, int col) {
            Component result = super.prepareRenderer(renderer, row, col);
            if (!isRowSelected(row)) {
                result.setBackground(row % 2 == 0 ? new Color(12, 36, 43) : new Color(15, 42, 49));
                result.setForeground(col == 5 ? GREEN : WHITE);
            }
            if (result instanceof JComponent) ((JComponent) result).setBorder(new EmptyBorder(0, 10, 0, 10));
            return result;
        }
    };
    private final JLabel clock = label("--:--:--", GOLD, new Font("Consolas", Font.BOLD, 17));
    private final JLabel clockZone = label("IDŐZÓNA / EUROPE/BUDAPEST", GOLD, new Font("Consolas", Font.BOLD, 11));
    private final JLabel identity = label("VENDÉG MÓD", MUTED, BOLD);
    private final JLabel status = label("A katalógus betöltése...", MUTED, UI_FONT);
    private final JLabel pageInfo = label("1 / 1", WHITE, BOLD);
    private final JLabel itemCount = label("0 JÁTÉK", GREEN, BOLD);
    private final NeonButton playerButton = new NeonButton("◈  JÁTÉKOS BELÉPÉS", false);
    private final NeonButton adminButton = new NeonButton("★  ADMIN MÓD", true);
    private final NeonButton logoutButton = new NeonButton("↪  KIJELENTKEZÉS", false);
    private final NeonButton connectionButton = new NeonButton("⚙  SZERVER BEÁLLÍTÁS", false);
    private final NeonButton loansButton = new NeonButton("▤  SAJÁT KÖLCSÖNZÉSEIM", false);
    private final NeonButton myReservationsButton = new NeonButton("▤  SAJÁT FOGLALÁSAIM", false);
    private final NeonButton addGameButton = new NeonButton("＋  ÚJ JÁTÉK FELVÉTELE", true);
    private final NeonButton usersButton = new NeonButton("♙  JÁTÉKOSOK", false);
    private final NeonButton reservationsButton = new NeonButton("▣  FOGLALÁSOK / ÁTVÉTEL", true);
    private final NeonButton editGameButton = new NeonButton("✎  JÁTÉK MÓDOSÍTÁSA", false);
    private final NeonButton activeGameButton = new NeonButton("◈  AKTÍV / INAKTÍV", false);
    private final NeonButton adminLoansButton = new NeonButton("▤  ADMIN KÖLCSÖNZÉSEK", false);
    private final NeonButton adminMessagesButton = new NeonButton("✉  ÜZENETEK", false);
    private final NeonButton visibilityButton = new NeonButton("◉  WEBOLDAL NYILVÁNOSSÁGA", false);
    private final NeonButton borrowButton = new NeonButton("✦  LEFOGLALOM", true);
    private final NeonButton prevButton = new NeonButton("◀  ELŐZŐ", false);
    private final NeonButton nextButton = new NeonButton("KÖVETKEZŐ  ▶", false);

    // A lekérdezés nem blokkolhatja a Swing UI-szálát.
    private final javax.swing.Timer notificationPoll = new javax.swing.Timer(5000, e -> checkAdminNotifications());
    private final javax.swing.Timer notificationFlash = new javax.swing.Timer(400, e -> tickNotificationFlash());
    private boolean notificationBusy = false;
    private boolean reservationBaseline = false;
    private boolean messageBaseline = false;
    private boolean notificationPulse = false;
    private int notificationFlashTicks = 0;
    private final Set<String> knownPendingReservations = new HashSet<>();
    private final Set<String> unseenReservations = new HashSet<>();
    private final Set<String> knownUnreadMessages = new HashSet<>();
    private int unreadMessages = 0;
    private JWindow notificationToast;

    private String token;
    private String role = "guest";
    private int currentPage = 1, lastPage = 1;
    private int searchRevision = 0;
    private final javax.swing.Timer liveSearch = new javax.swing.Timer(520, e -> loadGames(1));
    private List<Map<String, Object>> rows = Collections.emptyList();

    public static void main(String[] args) {
        installArcadeTheme();
        SwingUtilities.invokeLater(() -> {
            String configured = args.length > 0 ? args[0] : PREFS.get(PREF_API, DEFAULT_API);
            String apiBase;
            try { apiBase = normalizeApiUrl(configured); }
            catch (IllegalArgumentException ex) { apiBase = DEFAULT_API; }
            RetroClient client = new RetroClient(apiBase);
            client.setVisible(true);
        });
    }

    private RetroClient(String apiBase) {
        super("RETRO JÁTÉK KÖLCSÖNZŐ  //  CONTROL v" + APP_VERSION);
        api = new Api(apiBase);
        setIconImages(brandIcons());
        // A Windows ablak X gombja is ugyanazt a kilépési megerősítést mutatja.
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { confirmExit(); }
        });
        // A látványtervek 16:9-es asztali kompozícióját követjük, kisebb monitorokon is használhatóan.
        Dimension monitor = Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.min(1630, Math.max(1080, monitor.width - 55)),
                Math.min(924, Math.max(700, monitor.height - 65)));
        setMinimumSize(new Dimension(1040, 680));
        setLocationRelativeTo(null);
        setContentPane(new ArcadeBackground());
        setLayout(new BorderLayout());

        JPanel content = new JPanel(new BorderLayout(13, 13));
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(10, 13, 9, 13));
        add(content, BorderLayout.CENTER);
        JPanel headerArea = new JPanel(new BorderLayout(0, 6));
        headerArea.setOpaque(false);
        headerArea.add(new Hero(), BorderLayout.NORTH);
        adminTopMenu.setOpaque(false);
        JScrollPane topScroll = new JScrollPane(adminTopMenu,
                JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        topScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, LINE));
        topScroll.setOpaque(false); topScroll.getViewport().setOpaque(false);
        topScroll.getHorizontalScrollBar().setUnitIncrement(22);
        topScroll.getHorizontalScrollBar().setUI(arcadeScrollUi());
        topScroll.setPreferredSize(new Dimension(1, 46));
        headerArea.add(topScroll, BorderLayout.SOUTH);
        topBarScroll = topScroll;
        content.add(headerArea, BorderLayout.NORTH);

        JPanel work = new JPanel(new BorderLayout(13, 0));
        work.setOpaque(false);
        content.add(work, BorderLayout.CENTER);
        work.add(createSidebar(), BorderLayout.WEST);
        centerScreens.setOpaque(false);
        centerScreens.add(createLibrary(), "catalog");
        centerScreens.add(createInbox(), "messages");
        adminWorkspace.setOpaque(false);
        centerScreens.add(adminWorkspace, "workspace");
        work.add(centerScreens, BorderLayout.CENTER);

        JPanel credit = new JPanel(new BorderLayout());
        credit.setOpaque(false);
        credit.setBorder(new EmptyBorder(3, 8, 1, 8));
        JPanel creditLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 0));
        creditLeft.setOpaque(false);
        JLabel creditController = new JLabel(new MenuIcon("games"));
        creditLeft.add(creditController);
        creditLeft.add(label("Készítette: Farkas Tamás   •   Retro Control v" + APP_VERSION, GOLD,
                new Font("Segoe UI", Font.BOLD, 12)));
        credit.add(creditLeft, BorderLayout.WEST);
        JPanel creditRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        creditRight.setOpaque(false);
        NeonButton aboutFooter = new NeonButton("NÉVJEGY", false);
        aboutFooter.setPreferredSize(new Dimension(132, 31));
        aboutFooter.addActionListener(e -> showAbout());
        // A látványterv technológiai ikonjai betűkészlettől független
        // vektoros piktogramok, nem hiányzó Unicode-karakterek.
        creditRight.add(footerTechnology("java", "Java"));
        creditRight.add(footerDivider());
        creditRight.add(footerTechnology("laravel", "Laravel"));
        creditRight.add(footerDivider());
        creditRight.add(footerTechnology("mysql", "MySQL"));
        creditRight.add(Box.createHorizontalStrut(12));
        creditRight.add(aboutFooter);
        credit.add(creditRight, BorderLayout.EAST);
        content.add(credit, BorderLayout.SOUTH);

        new javax.swing.Timer(1000, e -> refreshClock()).start();
        refreshClock();
        liveSearch.setRepeats(false);
        notificationPoll.setInitialDelay(5000);
        notificationFlash.setRepeats(true);
        refreshAccess();
        loadGames(1);
    }

    private JPanel createSidebar() {
        RoundedPanel sidebar = new RoundedPanel(SIDEBAR);
        sidebar.setPreferredSize(new Dimension(225, 100));
        sidebar.setLayout(new BorderLayout(0, 12));
        sidebar.setBorder(new EmptyBorder(17, 10, 12, 10));

        JLabel brand = label("RETRO  /  CONTROL", GREEN, new Font("Consolas", Font.BOLD, 16));
        brand.setBorder(new EmptyBorder(0, 9, 8, 0));
        sidebar.add(brand, BorderLayout.NORTH);

        sidebarOptions = new JPanel();
        sidebarOptions.setOpaque(false);
        sidebarOptions.setLayout(new BoxLayout(sidebarOptions, BoxLayout.Y_AXIS));
        JScrollPane menuScroll = new JScrollPane(sidebarOptions,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        menuScroll.setOpaque(false);
        menuScroll.getViewport().setOpaque(false);
        menuScroll.setBorder(null);
        menuScroll.getVerticalScrollBar().setUnitIncrement(18);
        menuScroll.getVerticalScrollBar().setUI(arcadeScrollUi());
        menuScroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        sidebar.add(menuScroll, BorderLayout.CENTER);

        // A készítő neve, a verzió és a Névjegy már csak az alsó alkalmazássávban szerepel.
        // A bal menü így teljes egészében a navigációé marad.
        return sidebar;
    }

    private void sidebarHeading(JPanel list, String title) {
        Color headingColor = ("RENDSZER".equals(title) || "MUNKAMENET".equals(title)
                || "BEÁLLÍTÁSOK".equals(title) || "FIÓK".equals(title))
                ? ("MUNKAMENET".equals(title) ? new Color(200, 150, 244)
                    : new Color(144, 187, 208)) : MUTED;
        JLabel heading = label(title, headingColor, new Font("Segoe UI", Font.BOLD, 11));
        heading.setBorder(new EmptyBorder(15, 12, 7, 2));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        list.add(heading);
    }

    private void nav(JPanel place, String key, String title, String glyph, Runnable action, boolean top) {
        NavButton b = new NavButton(title, glyph, top);
        b.addActionListener(e -> action.run());
        navigationButtons.computeIfAbsent(key, k -> new ArrayList<>()).add(b);
        if (!top) {
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43));
            b.setPreferredSize(new Dimension(215, 43));
        }
        place.add(b);
        if (!top) place.add(Box.createVerticalStrut(5));
    }

    private void refreshNavigation() {
        if (sidebarOptions == null) return;
        boolean admin = token != null && "admin".equals(role);
        boolean player = token != null && "player".equals(role);
        navigationButtons.clear();
        sidebarOptions.removeAll();
        adminTopMenu.removeAll();

        if (admin) {
            sidebarHeading(sidebarOptions, "ADMINISZTRÁCIÓ");
            nav(sidebarOptions, "games", "Játékok kezelése", "games", this::openCatalog, false);
            nav(sidebarOptions, "new", "Új játék", "plus", this::showNewGame, false);
            nav(sidebarOptions, "reservations", "Foglalások / átvétel", "calendar", this::showAdminReservations, false);
            nav(sidebarOptions, "loans", "Kölcsönzések", "loan", this::showAdminLoans, false);
            nav(sidebarOptions, "users", "Játékosok", "users", this::showUsers, false);
            nav(sidebarOptions, "messages", "Üzenetek", "mail", this::showAdminMessages, false);
            nav(sidebarOptions, "site", "Weboldal állapota", "globe", this::showSiteVisibility, false);
            sidebarHeading(sidebarOptions, "RENDSZER");
            nav(sidebarOptions, "settings", "Szerver beállítása", "settings", this::showConnectionSettings, false);
            nav(sidebarOptions, "timezone", "Időzóna kiválasztása", "timezone", this::showTimezoneSettings, false);
            nav(sidebarOptions, "help", "Súgó / útmutató", "help", this::showHelp, false);
            sidebarHeading(sidebarOptions, "MUNKAMENET");
            nav(sidebarOptions, "logout", "Kijelentkezés", "logout", this::logout, false);
            nav(sidebarOptions, "exit", "Kilépés", "exit", this::confirmExit, false);

            nav(adminTopMenu, "games", "JÁTÉKOK", "games", this::openCatalog, true);
            nav(adminTopMenu, "new", "ÚJ JÁTÉK", "plus", this::showNewGame, true);
            nav(adminTopMenu, "reservations", "FOGLALÁSOK", "calendar", this::showAdminReservations, true);
            nav(adminTopMenu, "loans", "KÖLCSÖNZÉSEK", "loan", this::showAdminLoans, true);
            nav(adminTopMenu, "users", "JÁTÉKOSOK", "users", this::showUsers, true);
            nav(adminTopMenu, "messages", "ÜZENETEK", "mail", this::showAdminMessages, true);
            nav(adminTopMenu, "site", "WEBOLDAL", "globe", this::showSiteVisibility, true);
            nav(adminTopMenu, "timezone", "IDŐZÓNA", "timezone", this::showTimezoneSettings, true);
            // Súgó az oldalsávon marad: nem ismétlődik a felső menüben.
        } else {
            sidebarHeading(sidebarOptions, "JÁTÉKTÉR");
            nav(sidebarOptions, "games", "Játékkatalógus", "games", this::openCatalog, false);
            if (player) {
                nav(sidebarOptions, "myreservations", "Saját foglalások", "calendar", this::showMyReservations, false);
                nav(sidebarOptions, "myloans", "Saját kölcsönzések", "loan", this::showMyLoans, false);
                // A fiókműveletek a beállítások után, a munkamenetnél találhatók.
            } else {
                nav(sidebarOptions, "login", "Játékos belépés", "users", () -> login(false), false);
                nav(sidebarOptions, "adminlogin", "Admin belépés", "shield", () -> login(true), false);
            }
            sidebarHeading(sidebarOptions, "BEÁLLÍTÁSOK");
            nav(sidebarOptions, "settings", "Szerverkapcsolat", "settings", this::showConnectionSettings, false);
            nav(sidebarOptions, "help", "Súgó / útmutató", "help", this::showHelp, false);
            sidebarHeading(sidebarOptions, "MUNKAMENET");
            if (player) nav(sidebarOptions, "logout", "Kijelentkezés", "logout", this::logout, false);
            nav(sidebarOptions, "exit", "Kilépés", "exit", this::confirmExit, false);
        }
        if (topBarScroll != null) topBarScroll.setVisible(admin);
        sidebarOptions.revalidate(); sidebarOptions.repaint();
        adminTopMenu.revalidate(); adminTopMenu.repaint();
        markNav(activeMenuKey);
        updateNotificationIndicators();
    }

    private void markNav(String key) {
        activeMenuKey = key;
        for (Map.Entry<String, List<NavButton>> entry : navigationButtons.entrySet()) {
            for (NavButton b : entry.getValue()) b.setSelected(entry.getKey().equals(key));
        }
    }

    private void showAdminView(String key, JComponent content) {
        if (!"admin".equals(role)) return;
        RoundedPanel page = new RoundedPanel(CARD);
        page.setLayout(new BorderLayout());
        page.setBorder(new EmptyBorder(18, 21, 18, 21));
        page.add(content, BorderLayout.CENTER);
        adminWorkspace.removeAll();
        adminWorkspace.add(page, BorderLayout.CENTER);
        centerCards.show(centerScreens, "workspace");
        adminWorkspace.revalidate(); adminWorkspace.repaint();
        markNav(key);
    }

    private JPanel createLibrary() {
        RoundedPanel panel = new RoundedPanel(CARD);
        panel.setBorder(new EmptyBorder(12, 14, 9, 14));
        panel.setLayout(new BorderLayout(0, 8));

        JPanel top = new JPanel(new BorderLayout(10, 6));
        top.setOpaque(false);
        JPanel titleLine = new JPanel(new BorderLayout());
        titleLine.setOpaque(false);
        JLabel catalogTitle = label("JÁTÉKARCHÍVUM", WHITE, new Font("Segoe UI", Font.BOLD, 24));
        catalogTitle.setIcon(new MenuIcon("games"));
        catalogTitle.setIconTextGap(12);
        titleLine.add(catalogTitle, BorderLayout.WEST);
        titleLine.add(itemCount, BorderLayout.EAST);
        top.add(titleLine, BorderLayout.NORTH);

        JPanel toolbar = new JPanel(new BorderLayout(10, 0));
        toolbar.setOpaque(false);
        search.setToolTipText("Gyorskereső: gépelés közben automatikusan keresünk, pl. Max Payne");
        search.putClientProperty("placeholder", "Gyorskeresés… (játékcím, kiadó, kulcsszó…)");
        search.getDocument().addDocumentListener(new DocumentListener() {
            private void changed() { liveSearch.restart(); }
            @Override public void insertUpdate(DocumentEvent e) { changed(); }
            @Override public void removeUpdate(DocumentEvent e) { changed(); }
            @Override public void changedUpdate(DocumentEvent e) { changed(); }
        });
        search.addActionListener(e -> { liveSearch.stop(); loadGames(1); });
        RoundedPanel catalogSearchField = new RoundedPanel(FIELD, new Color(46, 118, 110), 13);
        catalogSearchField.setLayout(new BorderLayout(8, 0));
        catalogSearchField.setBorder(new EmptyBorder(2, 12, 2, 8));
        JLabel searchHint = new JLabel(new MenuIcon("search"));
        catalogSearchField.add(searchHint, BorderLayout.WEST);
        search.setBorder(new EmptyBorder(5, 6, 5, 3));
        search.setPreferredSize(new Dimension(200, 36));
        catalogSearchField.add(search, BorderLayout.CENTER);
        toolbar.add(catalogSearchField, BorderLayout.CENTER);
        JPanel findActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        findActions.setOpaque(false);
        NeonButton find = new NeonButton("RÉSZLETES SZŰRŐK", true).compact();
        NeonButton refresh = new NeonButton("FRISSÍTÉS", false).compact();
        NeonButton clear = new NeonButton("SZŰRŐK TÖRLÉSE", false).compact();
        // Az ikonok és a teljes feliratok együtt is férjenek el.
        find.setPreferredSize(new Dimension(205, 38));
        clear.setPreferredSize(new Dimension(168, 38));
        refresh.setPreferredSize(new Dimension(128, 38));
        final JPanel[] filterPanel = {null};
        find.addActionListener(e -> {
            if (filterPanel[0] == null) return;
            boolean visible = !filterPanel[0].isVisible();
            filterPanel[0].setVisible(visible);
            find.setText(visible ? "RÉSZLETES SZŰRŐK" : "SZŰRŐK MEGNYITÁSA");
            find.getParent().revalidate();
            if (getContentPane() != null) getContentPane().revalidate();
        });
        refresh.addActionListener(e -> loadGames(currentPage));
        clear.addActionListener(e -> clearCatalogFilters());
        findActions.add(find);
        findActions.add(clear);
        findActions.add(refresh);
        toolbar.add(findActions, BorderLayout.EAST);
        top.add(toolbar, BorderLayout.CENTER);

        // Teljes adatbázist átfogó, külön-külön és együtt is használható szűrők.
        RoundedPanel advanced = new RoundedPanel(new Color(8, 39, 43), new Color(32, 113, 103), 18);
        advanced.setLayout(new BorderLayout(0, 7));
        advanced.setName("catalogAdvancedFilters");
        filterPanel[0] = advanced;
        advanced.setBorder(new EmptyBorder(5, 10, 6, 10));
        advanced.add(label("RÉSZLETES SZŰRÉS  •  A teljes adatbázisban  •  Kattints egy oszlopfejlécre a rendezéshez",
                MUTED, new Font("Segoe UI", Font.BOLD, 11)), BorderLayout.NORTH);
        JPanel filterGrid = new JPanel(new GridLayout(1, 6, 9, 0));
        filterGrid.setOpaque(false);
        catalogGenre.setToolTipText("Műfaj részlete alapján keres: például Akció, RPG");
        catalogGenre.putClientProperty("placeholder", "Összes műfaj");
        catalogPlatform.putClientProperty("placeholder", "Összes platform");
        catalogPublisher.putClientProperty("placeholder", "Összes kiadó");
        catalogYear.putClientProperty("placeholder", "Év (tól)");
        catalogYearTo.putClientProperty("placeholder", "Év (ig)");
        catalogPlatform.setToolTipText("Platform részlete alapján keres: például PC, Win98");
        catalogPublisher.setToolTipText("Kiadó alapján keres: például Electronic Arts");
        catalogYear.setToolTipText("Megjelenési év kezdete (1970–2100)");
        catalogYearTo.setToolTipText("Megjelenési év vége (1970–2100)");
        catalogStatus.setToolTipText("A tényleges készletállapot szerint szűr");
        catalogStatus.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        catalogStatus.setForeground(WHITE);
        catalogStatus.setBackground(FIELD);
        filterGrid.add(catalogFilterCell("MŰFAJ", catalogGenre));
        filterGrid.add(catalogFilterCell("PLATFORM", catalogPlatform));
        filterGrid.add(catalogFilterCell("KIADÓ", catalogPublisher));
        JPanel yearInterval = new JPanel(new GridLayout(1, 2, 6, 0));
        yearInterval.setOpaque(false);
        yearInterval.add(catalogYear);
        yearInterval.add(catalogYearTo);
        filterGrid.add(catalogFilterCell("MEGJELENÉS ÉVE", yearInterval));
        filterGrid.add(catalogFilterCell("ÁLLAPOT", catalogStatus));
        JPanel resetCell = new JPanel(new BorderLayout(0, 4)); resetCell.setOpaque(false);
        resetCell.add(label("SZŰRŐK", MUTED, new Font("Segoe UI", Font.BOLD, 11)), BorderLayout.NORTH);
        NeonButton resetFilters = new NeonButton("SZŰRŐK TÖRLÉSE", false).compact();
        resetFilters.addActionListener(e -> clearCatalogFilters());
        resetCell.add(resetFilters, BorderLayout.CENTER);
        filterGrid.add(resetCell);
        advanced.add(filterGrid, BorderLayout.CENTER);
        top.add(advanced, BorderLayout.SOUTH);
        watchCatalogFilter(catalogGenre);
        watchCatalogFilter(catalogPlatform);
        watchCatalogFilter(catalogPublisher);
        watchCatalogFilter(catalogYear);
        watchCatalogFilter(catalogYearTo);
        catalogYear.addActionListener(e -> loadGames(1));
        catalogYearTo.addActionListener(e -> loadGames(1));
        catalogStatus.addActionListener(e -> { if (!catalogFiltersResetting) liveSearch.restart(); });
        JPanel catalogHeader = new JPanel(new BorderLayout(0, 8));
        catalogHeader.setOpaque(false);
        catalogHeader.add(top, BorderLayout.NORTH);
        adminQuickActions.setOpaque(false);
        adminQuickActions.setPreferredSize(new Dimension(0, 36));
        catalogEdit.setText("SZERKESZTÉS");
        catalogActive.setText("JÁTÉK INAKTIVÁLÁSA");
        catalogNew.setText("⊕  ÚJ JÁTÉK");
        catalogWithdraw.setText("▣  JÁTÉK KIVONÁSA");
        catalogDelete.setText("▤  VÉGLEGES TÖRLÉS");
        catalogRefresh.setText("↻  FRISSÍTÉS");
        catalogEdit.compact(); catalogActive.compact(); catalogNew.amberStyle().compact();
        catalogWithdraw.compact(); catalogDelete.compact(); catalogRefresh.compact();
        catalogEdit.addActionListener(e -> editGame());
        catalogActive.addActionListener(e -> toggleGameActive());
        catalogNew.addActionListener(e -> showNewGame());
        catalogWithdraw.addActionListener(e -> withdrawSelectedGame());
        catalogDelete.addActionListener(e -> deleteSelectedGamePermanently());
        catalogRefresh.addActionListener(e -> loadGames(currentPage));
        adminQuickActions.add(catalogEdit);
        adminQuickActions.add(catalogWithdraw);
        adminQuickActions.add(catalogActive);
        adminQuickActions.add(catalogNew);
        adminQuickActions.add(catalogDelete);
        adminQuickActions.add(catalogRefresh);
        RoundedPanel adminQuickBlock = new RoundedPanel(new Color(9, 38, 42), LINE, 18);
        adminQuickBlock.setLayout(new BorderLayout(10, 0));
        JLabel actionTitle = label("JÁTÉK KEZELÉSE", GREEN, new Font("Segoe UI", Font.BOLD, 12));
        actionTitle.setIcon(new MenuIcon("games"));
        actionTitle.setIconTextGap(8);
        actionTitle.setPreferredSize(new Dimension(155, 37));
        adminQuickBlock.add(actionTitle, BorderLayout.WEST);
        adminQuickBlock.add(adminQuickActions, BorderLayout.CENTER);
        adminQuickBlock.setBorder(new EmptyBorder(4, 10, 4, 10));
        catalogHeader.add(adminQuickBlock, BorderLayout.SOUTH);
        // A különböző felbontásokon nem préseljük olvashatatlanul keskenyre a gombokat.
        adminQuickBlock.addComponentListener(new ComponentAdapter() {
            private int previousColumns = -1;
            @Override public void componentResized(ComponentEvent event) {
                int columns = adminQuickBlock.getWidth() >= 1080 ? 6 : 3;
                if (columns == previousColumns) return;
                previousColumns = columns;
                adminQuickActions.setLayout(new GridLayout(columns == 6 ? 1 : 2, columns, 7, 5));
                int height = columns == 6 ? 41 : 78;
                adminQuickActions.setPreferredSize(new Dimension(0, height));
                adminQuickBlock.revalidate();
            }
        });
        adminQuickBlock.setName("adminQuickBlock");
        adminQuickActions.setName("adminQuickActions");
        this.adminQuickBlock = adminQuickBlock;
        panel.add(catalogHeader, BorderLayout.NORTH);

        table.setFont(UI_FONT);
        table.setRowHeight(36);
        table.setForeground(WHITE);
        table.setBackground(FIELD);
        table.setGridColor(new Color(27, 68, 71));
        table.setShowVerticalLines(false);
        table.setSelectionBackground(new Color(19, 122, 99));
        table.setSelectionForeground(WHITE);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setPreferredSize(new Dimension(10, 42));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer header = new DefaultTableCellRenderer();
        header.setForeground(GREEN);
        header.setBackground(new Color(16, 60, 62));
        header.setFont(new Font("Segoe UI", Font.BOLD, 12));
        header.setBorder(new EmptyBorder(0, 9, 0, 9));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable grid, Object value,
                    boolean selected, boolean focus, int row, int col) {
                JLabel result = (JLabel) super.getTableCellRendererComponent(grid, value, selected, focus, row, col);
                int modelCol = grid.convertColumnIndexToModel(col);
                String key = catalogColumnSortKey(modelCol);
                result.setText(String.valueOf(value) + (key.equals(catalogSortKey)
                        ? ("asc".equals(catalogSortDirection) ? "  ▲" : "  ▼") : ""));
                result.setForeground(GREEN);
                result.setBackground(new Color(16, 60, 62));
                result.setFont(new Font("Segoe UI", Font.BOLD, 12));
                result.setBorder(new EmptyBorder(0, 9, 0, 9));
                result.setHorizontalAlignment(SwingConstants.LEFT);
                return result;
            }
        });
        table.getTableHeader().setToolTipText("Kattints az oszlopra: növekvő / csökkenő rendezés a teljes adatbázisban.");
        table.getTableHeader().addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int viewCol = table.columnAtPoint(e.getPoint());
                if (viewCol < 0) return;
                String key = catalogColumnSortKey(table.convertColumnIndexToModel(viewCol));
                if (catalogSortKey.equals(key)) {
                    catalogSortDirection = "asc".equals(catalogSortDirection) ? "desc" : "asc";
                } else {
                    catalogSortKey = key;
                    catalogSortDirection = "asc";
                }
                loadGames(1);
                table.getTableHeader().repaint();
            }
        });
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        table.getColumnModel().getColumn(0).setMinWidth(68);
        table.getColumnModel().getColumn(0).setMaxWidth(85);
        table.getColumnModel().getColumn(0).setPreferredWidth(78);
        table.getColumnModel().getColumn(1).setPreferredWidth(320);
        table.getColumnModel().getColumn(2).setPreferredWidth(100);
        table.getColumnModel().getColumn(3).setPreferredWidth(120);
        table.getColumnModel().getColumn(4).setMinWidth(78);
        table.getColumnModel().getColumn(4).setMaxWidth(95);
        table.getColumnModel().getColumn(4).setPreferredWidth(85);
        DefaultTableCellRenderer centered = new DefaultTableCellRenderer();
        centered.setHorizontalAlignment(SwingConstants.CENTER);
        table.getColumnModel().getColumn(0).setCellRenderer(centered);
        table.getColumnModel().getColumn(4).setCellRenderer(centered);
        table.getColumnModel().getColumn(5).setPreferredWidth(140);
        table.getColumnModel().getColumn(5).setCellRenderer(new StatusBadgeRenderer());
        table.getColumnModel().getColumn(6).setMinWidth(48);
        table.getColumnModel().getColumn(6).setMaxWidth(60);
        table.getColumnModel().getColumn(6).setPreferredWidth(52);
        table.getColumnModel().getColumn(6).setCellRenderer(new MoreActionsRenderer());
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if ("admin".equals(role)) {
                    if (table.columnAtPoint(e.getPoint()) == 6) {
                        showCatalogRowMenu(e.getPoint());
                        return;
                    }
                    if (e.getClickCount() == 2) editGame();
                } else if (e.getClickCount() == 2) showDetails();
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) updateCatalogActions();
        });
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        JScrollPane scroll = styledScroll(table);
        panel.add(tableCard(scroll), BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(4, 4));
        footer.setOpaque(false);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        openGameButton.addActionListener(e -> showDetails());
        actions.add(openGameButton);
        actions.add(borrowButton);
        borrowButton.addActionListener(e -> borrow());
        actions.add(Box.createHorizontalStrut(20));
        prevButton.addActionListener(e -> { if (currentPage > 1) loadGames(currentPage - 1); });
        nextButton.addActionListener(e -> { if (currentPage < lastPage) loadGames(currentPage + 1); });
        actions.add(prevButton);
        actions.add(pageInfo);
        actions.add(nextButton);
        footer.add(actions, BorderLayout.NORTH);
        status.setBorder(new EmptyBorder(0, 5, 0, 0));
        status.setIcon(new MenuIcon("check"));
        status.setIconTextGap(7);
        footer.add(status, BorderLayout.SOUTH);
        panel.add(footer, BorderLayout.SOUTH);
        return panel;
    }

    /** A sorvégi hárompontos gomb valódi funkciókat nyit: ugyanazokat, mint a felső gombok. */
    private void showCatalogRowMenu(Point point) {
        int row = table.rowAtPoint(point);
        if (row < 0 || !"admin".equals(role)) return;
        table.setRowSelectionInterval(row, row);
        JPopupMenu menu = new JPopupMenu();
        JMenuItem edit = new JMenuItem("Szerkesztés"); edit.addActionListener(e -> editGame());
        JMenuItem change = new JMenuItem("Aktiválás / inaktiválás"); change.addActionListener(e -> toggleGameActive());
        JMenuItem withdraw = new JMenuItem("Játék kivonása");withdraw.addActionListener(e -> withdrawSelectedGame());
        JMenuItem delete = new JMenuItem("Végleges törlés");delete.addActionListener(e -> deleteSelectedGamePermanently());
        menu.add(edit);menu.add(change);menu.add(withdraw);menu.addSeparator();menu.add(delete);
        menu.show(table, point.x, point.y);
    }

    private void refreshAccess() {
        boolean guest = token == null;
        boolean player = !guest && "player".equals(role);
        boolean admin = !guest && "admin".equals(role);
        playerButton.setEnabled(guest);
        adminButton.setEnabled(guest);
        logoutButton.setEnabled(!guest);
        // A kapcsolat tesztelése bejelentkezve is elérhető; csak a szerverváltáshoz kell kilépni.
        connectionButton.setEnabled(true);
        loansButton.setEnabled(player);
        myReservationsButton.setEnabled(player);
        borrowButton.setEnabled(player);
        addGameButton.setEnabled(admin);
        editGameButton.setEnabled(admin);
        activeGameButton.setEnabled(admin);
        reservationsButton.setEnabled(admin);
        usersButton.setEnabled(admin);
        adminLoansButton.setEnabled(admin);
        adminMessagesButton.setEnabled(admin);
        visibilityButton.setEnabled(admin);
        prevButton.setEnabled(currentPage > 1);
        nextButton.setEnabled(currentPage < lastPage);
        borrowButton.setVisible(player);
        if (adminQuickBlock != null) adminQuickBlock.setVisible(admin);
        openGameButton.setText(admin ? "JÁTÉK SZERKESZTÉSE" : "JÁTÉK ADATLAPJA");
        updateCatalogActions();
        refreshNavigation();
    }

    private JPanel catalogFilterCell(String title, JComponent field) {
        JPanel cell = new JPanel(new BorderLayout(0, 4));
        cell.setOpaque(false);
        cell.add(label(title, MUTED, new Font("Segoe UI", Font.BOLD, 11)), BorderLayout.NORTH);
        cell.add(field, BorderLayout.CENTER);
        return cell;
    }

    private void watchCatalogFilter(JTextField field) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            private void update() { if (!catalogFiltersResetting) liveSearch.restart(); }
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { update(); }
        });
        field.addActionListener(e -> { liveSearch.stop(); loadGames(1); });
    }

    private void clearCatalogFilters() {
        liveSearch.stop();
        catalogFiltersResetting = true;
        try {
            search.setText("");
            catalogGenre.setText("");
            catalogPlatform.setText("");
            catalogPublisher.setText("");
            catalogYear.setText("");
            catalogYearTo.setText("");
            catalogStatus.setSelectedIndex(0);
        } finally { catalogFiltersResetting = false; }
        catalogSortKey = "title";
        catalogSortDirection = "asc";
        loadGames(1);
    }

    /** Egyetlen, engedélyezett SQL-rendezési kulcsot küldünk az API-nak. */
    private static String catalogColumnSortKey(int index) {
        return switch (index) {
            case 0 -> "id";
            case 2 -> "genre";
            case 3 -> "platform";
            case 4 -> "year";
            case 5 -> "status";
            default -> "title";
        };
    }

    private void loadGames(int page) {
        liveSearch.stop();
        int revision = ++searchRevision;
        String yearFrom = catalogYear.getText().trim();
        String yearTo = catalogYearTo.getText().trim();
        for (String year : new String[]{yearFrom, yearTo}) {
            if (!year.isEmpty() && !year.matches("\\d{4}")) {
                status.setText("Az évszám négyjegyű legyen, például 1998."); return;
            }
            if (!year.isEmpty() && (Integer.parseInt(year) < 1970 || Integer.parseInt(year) > 2100)) {
                status.setText("A kereshető év 1970 és 2100 közé essen."); return;
            }
        }
        if (!yearFrom.isBlank() && !yearTo.isBlank() && Integer.parseInt(yearFrom) > Integer.parseInt(yearTo)) {
            status.setText("A kezdőév nem lehet nagyobb a záróévnél."); return;
        }
        String base = "admin".equals(role) ? "/admin/games" : "/games";
        StringBuilder path = new StringBuilder(base)
            .append("?page=").append(page).append("&per_page=20")
            .append("&search=").append(URLEncoder.encode(search.getText().trim(), StandardCharsets.UTF_8))
            .append("&genre=").append(URLEncoder.encode(catalogGenre.getText().trim(), StandardCharsets.UTF_8))
            .append("&platform=").append(URLEncoder.encode(catalogPlatform.getText().trim(), StandardCharsets.UTF_8))
            .append("&publisher=").append(URLEncoder.encode(catalogPublisher.getText().trim(), StandardCharsets.UTF_8))
            .append("&year_from=").append(URLEncoder.encode(yearFrom, StandardCharsets.UTF_8))
            .append("&year_to=").append(URLEncoder.encode(yearTo, StandardCharsets.UTF_8))
            .append("&sort=").append(catalogSortKey)
            .append("&direction=").append(catalogSortDirection);
        int filterIndex = catalogStatus.getSelectedIndex();
        String[] states = {"", "available", "reserved", "borrowed", "inactive"};
        if (filterIndex > 0 && filterIndex < states.length) {
            path.append("&status=").append(states[filterIndex]);
        }
        task("JÁTÉKARCHÍVUM BETÖLTÉSE...", () -> api.request("GET", path.toString(), null,
                "admin".equals(role) ? token : null), obj -> {
            if (revision != searchRevision) return;
            Map<String, Object> data = map(obj);
            rows = objects(data.get("data"));
            tableModel.setRowCount(0);
            for (Map<String, Object> g : rows) {
                tableModel.addRow(new Object[]{g.get("id"), str(g.get("title")), str(g.get("genre")),
                    str(g.get("platform")), str(g.get("release_year")), str(g.get("availability_text")), "•••"});
            }
            if (!rows.isEmpty()) table.setRowSelectionInterval(0, 0);
            updateCatalogActions();
            currentPage = integer(data.get("current_page"), 1);
            lastPage = integer(data.get("last_page"), 1);
            pageInfo.setText(currentPage + " / " + lastPage);
            itemCount.setText(str(data.get("total")) + " JÁTÉK");
            status.setText(rows.size() + " játék ezen az oldalon  •  "
                + str(data.get("total")) + " találat az adatbázisban  •  Rendezés: "
                + catalogSortKey + " " + ("asc".equals(catalogSortDirection) ? "↑" : "↓"));
            table.getTableHeader().repaint();
            refreshAccess();
        });
    }

    /** Későbbi tárhelyváltáshoz sem kell forráskódot átírni. Csak az URL-t mentjük el. */
    /** A kiválasztott időzónát kizárólag a helyi Windows-felhasználó Java Preferences tárolja. */
    private static ZoneId readDisplayTimezone() {
        try { return ZoneId.of(PREFS.get(PREF_TIMEZONE, DEFAULT_TIMEZONE.getId())); }
        catch (Exception ignored) { return DEFAULT_TIMEZONE; }
    }

    private void refreshClock() {
        ZoneId zone = displayTimezone;
        clock.setText(ZonedDateTime.now(zone).format(CLOCK_FORMAT));
        clockZone.setText("IDŐZÓNA / " + zone.getId().toUpperCase(Locale.ROOT));
        clock.setToolTipText("Megjelenítési időzóna: " + zone.getId());
    }

    /**
     * UTC / offsetes időpontok abszolút pillanatot jelentenek. Zóna nélküli
     * MySQL/Laravel datetime esetén a backend config/app.php UTC beállítása az alap.
     * Csak megjelenítési transzformáció: az API-nak nem küldünk átírt időpontot.
     */
    private static String convertDisplayTimestamp(String raw) {
        String txt = raw.trim().replace(' ', 'T');
        if (txt.isBlank()) return raw;
        try {
            Instant instant;
            try { instant = Instant.parse(txt); }
            catch (Exception ignored) {
                try { instant = OffsetDateTime.parse(txt).toInstant(); }
                catch (Exception ignoredOffset) {
                    instant = LocalDateTime.parse(txt).atZone(SOURCE_TIMEZONE).toInstant();
                }
            }
            return instant.atZone(displayTimezone).format(TIME_FORMAT);
        } catch (Exception ignored) {
            return raw;
        }
    }

    private static String zoneOffsetLabel(ZoneId zone) {
        String offset = ZonedDateTime.now(zone).getOffset().getId();
        return "UTC" + ("Z".equals(offset) ? "+00:00" : offset);
    }

    private static void updateTimezonePreview(JComboBox<String> zones, JLabel preview) {
        Object selected = zones.getSelectedItem();
        if (selected == null) {
            preview.setText("Nincs találat. Írj be másik várost vagy régiót.");
            return;
        }
        try {
            ZoneId zone = ZoneId.of(selected.toString());
            preview.setText("Helyi idő: " + ZonedDateTime.now(zone).format(CLOCK_FORMAT)
                    + "    •    " + zoneOffsetLabel(zone));
        } catch (Exception ex) { preview.setText("Válassz érvényes időzónát."); }
    }

    private void showTimezoneSettings() {
        if (!"admin".equals(role)) return;
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        RoundedPanel card = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        card.setLayout(new BorderLayout(0, 16));
        card.setBorder(new EmptyBorder(24, 28, 24, 28));

        JPanel fields = formBody();
        JLabel heading = label("IDŐZÓNA  /  MEGJELENÍTÉS", GREEN, new Font("Segoe UI", Font.BOLD, 23));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(heading); fields.add(Box.createVerticalStrut(10));
        JLabel subtitle = label("A helyi admin kliens óráját és dátumait állíthatod be.", MUTED, UI_FONT);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(subtitle); fields.add(Box.createVerticalStrut(18));

        JTextField filter = input(32);
        fieldRow(fields, "GYORSKERESŐ – VÁROS VAGY RÉGIÓ (pl. Budapest, London, Tokyo)", filter);
        JComboBox<String> zones = new JComboBox<>();
        zones.setFont(UI_FONT);
        zones.setForeground(WHITE);
        zones.setBackground(FIELD);
        zones.setMaximumRowCount(12);
        zones.setPrototypeDisplayValue("America/Argentina/Buenos_Aires");
        zones.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value,
                        int index, boolean selected, boolean focus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                l.setBackground(selected ? GREEN2 : FIELD);
                l.setForeground(WHITE);
                l.setFont(UI_FONT);
                if (value != null) {
                    ZoneId z = ZoneId.of(value.toString());
                    l.setText(z.getId().replace('_', ' ') + "   (" + zoneOffsetLabel(z) + ")");
                }
                return l;
            }
        });
        fieldRow(fields, "IDŐZÓNA (IANA-azonosító)", zones);
        JLabel preview = label("", GOLD, new Font("Segoe UI", Font.BOLD, 15));
        preview.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(preview); fields.add(Box.createVerticalStrut(18));
        JLabel current = label("Mentett időzóna: " + displayTimezone.getId(), GREEN, BOLD);
        current.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(current); fields.add(Box.createVerticalStrut(13));
        JTextArea explanation = textArea(3);
        explanation.setText("A beállítás újraindítás után is megmarad ezen a gépen.\n"
                + "A szerveren tárolt időpontokat és a foglalási határidőket nem módosítja.\n"
                + "Időzóna nélküli Laravel-dátumok forrása: UTC.");
        explanation.setEditable(false);
        explanation.setFocusable(false);
        explanation.setOpaque(false);
        explanation.setForeground(MUTED);
        explanation.setBorder(new EmptyBorder(1, 0, 0, 0));
        explanation.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(explanation);
        card.add(fields, BorderLayout.CENTER);

        List<String> allZones = new ArrayList<>(ZoneId.getAvailableZoneIds());
        Collections.sort(allZones);
        LinkedHashSet<String> ordered = new LinkedHashSet<>(Arrays.asList(
            "Europe/Budapest", "UTC", "Europe/London", "Europe/Berlin", "Europe/Paris",
            "Europe/Vienna", "Europe/Warsaw", "Europe/Bucharest", "Europe/Istanbul",
            "America/New_York", "America/Chicago", "America/Los_Angeles",
            "Asia/Dubai", "Asia/Tokyo", "Asia/Shanghai", "Australia/Sydney"));
        ordered.add(displayTimezone.getId());
        ordered.addAll(allZones);
        List<String> options = new ArrayList<>(ordered);
        Runnable search = () -> {
            String query = filter.getText().trim().toLowerCase(Locale.ROOT);
            String previously = (String) zones.getSelectedItem();
            DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
            for (String id : options) {
                if (query.isEmpty() || id.toLowerCase(Locale.ROOT).replace('_', ' ').contains(query))
                    model.addElement(id);
            }
            zones.setModel(model);
            if (previously != null && model.getIndexOf(previously) >= 0) zones.setSelectedItem(previously);
            else if (query.isEmpty()) zones.setSelectedItem(displayTimezone.getId());
            updateTimezonePreview(zones, preview);
        };
        zones.addActionListener(e -> updateTimezonePreview(zones, preview));
        filter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { search.run(); }
            @Override public void removeUpdate(DocumentEvent e) { search.run(); }
            @Override public void changedUpdate(DocumentEvent e) { search.run(); }
        });
        search.run();

        JPanel buttons = actionCard();
        NeonButton save = new NeonButton("IDŐZÓNA MENTÉSE", true);
        save.addActionListener(e -> {
            String selected = (String) zones.getSelectedItem();
            if (selected == null) { notifyUser("Először válassz időzónát."); return; }
            try {
                displayTimezone = ZoneId.of(selected);
                PREFS.put(PREF_TIMEZONE, displayTimezone.getId());
                refreshClock();
                current.setText("Mentett időzóna: " + displayTimezone.getId());
                updateTimezonePreview(zones, preview);
                notifyUser("Időzóna mentve: " + displayTimezone.getId()
                    + "\nA foglalások, kölcsönzések és játékosok időpontjai az újranyitott listákban már így látszanak.");
            } catch (Exception ex) { notifyUser("Érvénytelen időzóna."); }
        });
        NeonButton budapest = new NeonButton("BUDAPEST", false);
        budapest.addActionListener(e -> {
            filter.setText("");
            zones.setSelectedItem(DEFAULT_TIMEZONE.getId());
        });
        NeonButton back = new NeonButton("VISSZA", false);
        back.addActionListener(e -> openCatalog());
        buttons.add(budapest); buttons.add(save); buttons.add(back);
        card.add(buttons, BorderLayout.SOUTH);
        page.add(card, BorderLayout.NORTH);
        showAdminView("timezone", page);
    }

    private void showConnectionSettings() {
        boolean embedded = "admin".equals(role);
        JDialog d = embedded ? null : dialog("RETRO CONTROL  /  API-BEÁLLÍTÁSOK", 790, 480);
        JPanel area = new JPanel(new BorderLayout(0, 15)); area.setOpaque(false);
        RoundedPanel settingsCard = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        settingsCard.setLayout(new BorderLayout(0, 18));
        settingsCard.setBorder(new EmptyBorder(23, 25, 22, 25));
        JPanel fields = formBody();
        fields.add(label("SZERVERKAPCSOLAT  /  LARAVEL REST API", GREEN, new Font("Segoe UI", Font.BOLD, 24)));
        fields.add(Box.createVerticalStrut(9));
        JLabel detail = label("Állítsd be a Laravel backend elérési címét.", MUTED, UI_FONT);
        detail.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(detail);
        fields.add(Box.createVerticalStrut(17));
        JTextField endpoint = input(45);
        endpoint.setText(api.getBase());
        fieldRow(fields, "API-CÍM (például: http://127.0.0.1:8001/api)", endpoint);
        JLabel security = label("Biztonság: helyi szerveren HTTP, interneten HTTPS szükséges.", MUTED, UI_FONT);
        security.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(security);
        fields.add(Box.createVerticalStrut(8));
        JLabel info = label("Csak a szervercímet tároljuk, jelszót és tokent soha.", MUTED, UI_FONT);
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(info);
        if (token != null) {
            fields.add(Box.createVerticalStrut(12));
            JLabel locked = label("Be vagy jelentkezve. Új cím mentéséhez először jelentkezz ki.", GOLD, BOLD);
            locked.setAlignmentX(Component.LEFT_ALIGNMENT);
            fields.add(locked);
        }
        settingsCard.add(fields, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2)); buttons.setOpaque(false);
        NeonButton test = new NeonButton("KAPCSOLAT TESZTELÉSE", true);
        NeonButton save = new NeonButton("CÍM MENTÉSE", false);
        NeonButton defaults = new NeonButton("HELYI CÍM", false);
        NeonButton cancel = new NeonButton("VISSZA", false);
        defaults.addActionListener(e -> endpoint.setText(DEFAULT_API));
        test.addActionListener(e -> {
            final String url;
            try { url = normalizeApiUrl(endpoint.getText()); }
            catch (IllegalArgumentException ex) { notifyUser(ex.getMessage()); return; }
            test.setEnabled(false);
            task("API KAPCSOLAT ELLENŐRZÉSE...", () -> {
                Map<String, Object> payload = map(new Api(url).request("GET", "/ping", null, null));
                if (!"retro-game-api".equals(payload.get("service")))
                    throw new IOException("A megadott kiszolgáló nem a várt Retro API-választ adta.");
                return payload;
            }, ignored -> {
                test.setEnabled(true);
                notifyUser("Kapcsolat rendben!\nSzerver: " + url + "\nLaravel API elérhető.");
            }, () -> test.setEnabled(true));
        });
        save.addActionListener(e -> {
            final String url;
            try { url = normalizeApiUrl(endpoint.getText()); }
            catch (IllegalArgumentException ex) { notifyUser(ex.getMessage()); return; }
            if (token != null) { notifyUser("Előbb jelentkezz ki."); return; }
            api.setBase(url);
            PREFS.put(PREF_API, url);
            ++searchRevision;
            if (!embedded) d.dispose();
            status.setText("Szerver: " + url + "  |  Katalógus betöltése...");
            loadGames(1);
        });
        cancel.addActionListener(e -> { if (embedded) openCatalog(); else d.dispose(); });
        save.setEnabled(token == null);
        buttons.add(test); buttons.add(defaults); buttons.add(save); buttons.add(cancel);
        settingsCard.add(buttons, BorderLayout.SOUTH);
        area.add(settingsCard, BorderLayout.NORTH);
        if (embedded) showAdminView("settings", area);
        else { d.setContentPane(wrapDialog(d, area)); d.setVisible(true); }
    }


    private static String normalizeApiUrl(String raw) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Az API címe nem lehet üres.");
        String trimmed = raw.trim().replaceAll("/+$", "");
        URI uri;
        try { uri = URI.create(trimmed); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Érvénytelen API URL."); }
        String protocol = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.isBlank() || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
            throw new IllegalArgumentException("Adj meg egy teljes http(s) API URL-t, felhasználónév és paraméterek nélkül.");
        boolean local = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1");
        if (!"https".equals(protocol) && !(local && "http".equals(protocol)))
            throw new IllegalArgumentException("Távoli szerverhez HTTPS szükséges. HTTP csak a saját gépen engedélyezett.");
        String path = uri.getPath();
        if (path == null || path.isEmpty() || path.equals("/")) trimmed += "/api";
        else if (!path.equals("/api"))
            throw new IllegalArgumentException("Az API címe /api végződésű legyen (vagy csak a weboldal főcíme).");
        return trimmed;
    }

    /**
     * A felhasználó által jóváhagyott kompozíció adja a díszítőréteget.
     * A belépés NEM képernyőkép-alapú művelet: a felhasználó valódi JTextField /
     * JPasswordField komponensekbe gépel, és az eredeti API-végpontok dolgoznak.
     */
    private void loginWithApprovedVisual(boolean administrator) {
        String asset = administrator ? "/assets/admin-approved.png" : "/assets/player-approved.png";
        double scale = administrator ? 0.98 : 0.95;
        int nativeWidth = administrator ? 605 : 680;
        int nativeHeight = administrator ? 503 : 449;
        JDialog window = dialog(administrator ? "ADMINISZTRÁTORI BELÉPÉS" : "JÁTÉKOS BELÉPÉS",
                (int)Math.round(nativeWidth*scale), (int)Math.round(nativeHeight*scale));
        window.setResizable(false);
        ImageSkinPanel background = new ImageSkinPanel(asset);
        background.setLayout(null);
        background.getAccessibleContext().setAccessibleName(administrator
                ? "Retro Control – adminisztrátori belépés" : "Retro Control – játékos belépés");

        JTextField email = new JTextField();
        JPasswordField password = new JPasswordField();
        styleOverlayInput(email);
        styleOverlayInput(password);
        email.getAccessibleContext().setAccessibleName("E-mail-cím");
        password.getAccessibleContext().setAccessibleName("Jelszó");
        email.setToolTipText("Add meg az e-mail-címedet");
        password.setToolTipText("Add meg a jelszavadat");
        char echo = password.getEchoChar();
        if (administrator) {
            background.addScaled(email, 122, 207, 375, 29, scale);
            background.addScaled(password, 122, 289, 370, 30, scale);
        } else {
            background.addScaled(email, 100, 177, 283, 27, scale);
            background.addScaled(password, 100, 263, 273, 28, scale);
        }
        final boolean[] revealed = {false};
        final ImageSkinToggle check = new ImageSkinToggle(administrator ? 0 : 0);
        check.getAccessibleContext().setAccessibleName("Jelszó megjelenítése");
        Runnable toggle = () -> {
            revealed[0] = !revealed[0];
            check.setSelected(revealed[0]);
            password.setEchoChar(revealed[0] ? (char)0 : echo);
        };
        check.addActionListener(e -> toggle.run());
        if (administrator) background.addScaled(check, 65, 337, 211, 25, scale);
        else background.addScaled(check, 45, 315, 211, 29, scale);
        JButton eye = imageHitbox("Jelszó megjelenítése / elrejtése", toggle);
        if (administrator) background.addScaled(eye, 503, 285, 34, 37, scale);
        else background.addScaled(eye, 371, 259, 34, 36, scale);

        JButton close = imageHitbox("Belépés megszakítása", window::dispose);
        if (administrator) background.addScaled(close, 553, 11, 34, 33, scale);
        else background.addScaled(close, 594, 14, 58, 46, scale);
        JButton submit = imageHitbox(administrator ? "Admin belépés" : "Belépés", () -> {});
        if (administrator) background.addScaled(submit, 97, 383, 407, 50, scale);
        else background.addScaled(submit, 45, 362, 230, 53, scale);
        submit.addActionListener(e -> {
            if (email.getText().trim().isEmpty() || password.getPassword().length == 0) {
                notifyUser("Add meg az e-mail-címet és a jelszót."); return;
            }
            char[] chars = password.getPassword();
            String payload = "{\"email\":\"" + Json.escape(email.getText().trim())
                    + "\",\"password\":\"" + Json.escape(new String(chars)) + "\"}";
            Arrays.fill(chars, '\0');
            password.setText("");
            submit.setEnabled(false);
            String endpoint = administrator ? "/admin/login" : "/login";
            task("BELÉPÉS ELLENŐRZÉSE...", () -> api.request("POST", endpoint, payload, null), answer -> {
                Map<String,Object> data = map(answer);
                String accessToken = str(data.get("token"));
                if (accessToken.isBlank() || "–".equals(accessToken)) {
                    submit.setEnabled(true); error("A szerver nem adott hozzáférési tokent."); return;
                }
                token = accessToken;
                role = administrator ? "admin" : "player";
                Map<String,Object> user = map(data.get("user"));
                identity.setText((administrator ? "ADMIN: " : "JÁTÉKOS: ") + str(user.get("name")));
                identity.setForeground(administrator ? GOLD : GREEN);
                window.dispose();
                resetAdminNotifications();
                refreshAccess();
                openCatalog();
                if (administrator) {
                    notificationPoll.start();
                    checkAdminNotifications();
                }
                status.setText("✓ Sikeres " + (administrator ? "adminisztrátori" : "játékos") + " bejelentkezés");
                loadGames(1);
            }, () -> submit.setEnabled(true), cause -> {
                if (cause instanceof Api.RateLimitException limit) status.setText("⚠ Túl sok hibás próbálkozás. Újabb hibás jelszó előtt várj " + limit.seconds + " másodpercet.");
            });
        });
        window.setContentPane(background);
        window.getRootPane().setDefaultButton(submit);
        window.setVisible(true);
    }

    /** A Névjegy állandó szövegét pontosan a jóváhagyott terven mutatjuk,
     *  valódi bezáró vezérlőkkel és Esc támogatással. */
    private void showApprovedAbout() {
        double scale = 1.04;
        JDialog window = dialog("RETRO CONTROL  /  NÉVJEGY", (int)Math.round(846*scale), (int)Math.round(635*scale));
        window.setResizable(false);
        ImageSkinPanel image = new ImageSkinPanel("/assets/about-approved.png");
        image.setLayout(null);
        image.getAccessibleContext().setAccessibleName("Retro Játék Kölcsönző v2.4.1 – Névjegy");
        image.getAccessibleContext().setAccessibleDescription("Készítette: Farkas Tamás. Java Swing, Laravel REST API, MySQL, Sanctum, JSON. Szoftverfejlesztő és -tesztelő vizsgaremek.");
        image.addScaled(imageHitbox("Névjegy bezárása",window::dispose), 787, 1, 59, 49, scale);
        image.addScaled(imageHitbox("Bezárás",window::dispose), 674, 540, 160, 70, scale);
        window.setContentPane(image);
        window.setVisible(true);
    }

    private static void styleOverlayInput(JTextField field) {
        field.setOpaque(false);
        field.setForeground(WHITE);
        field.setCaretColor(GREEN);
        field.setSelectionColor(new Color(28,124,106));
        field.setSelectedTextColor(WHITE);
        field.setFont(new Font("Segoe UI",Font.PLAIN,15));
        field.setBorder(new EmptyBorder(0,0,0,0));
    }

    /** Átlátszó kattintható terület az eredeti rajzolt gomb fölött. */
    private static JButton imageHitbox(String accessibleName, Runnable action) {
        JButton button = new JButton();
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setToolTipText(accessibleName);
        button.getAccessibleContext().setAccessibleName(accessibleName);
        if (action != null) button.addActionListener(e -> action.run());
        return button;
    }

    private static final class ImageSkinToggle extends JToggleButton {
        ImageSkinToggle(int unused) {
            setOpaque(false);setContentAreaFilled(false);setFocusPainted(false);setBorderPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override protected void paintComponent(Graphics graphics) {
            if (!isSelected()) return;
            Graphics2D g=(Graphics2D)graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(GREEN);g.setStroke(new BasicStroke(2.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.drawLine(4,getHeight()/2,9,getHeight()/2+5);
            g.drawLine(9,getHeight()/2+5,18,getHeight()/2-5);
            g.dispose();
        }
    }

    private static final class ImageSkinPanel extends JPanel {
        private Image background;
        ImageSkinPanel(String resource) {
            setOpaque(true);setBackground(BG);
            try (java.io.InputStream input = RetroClient.class.getResourceAsStream(resource)) {
                if (input != null) background=ImageIO.read(input);
            } catch (IOException ignored) { }
        }
        void addScaled(Component component, int x, int y, int width, int height, double scale) {
            component.setBounds((int)Math.round(x*scale),(int)Math.round(y*scale),
                    (int)Math.round(width*scale),(int)Math.round(height*scale));
            add(component);
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (background == null) return;
            Graphics2D g=(Graphics2D)graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(background,0,0,getWidth(),getHeight(),null);
            g.dispose();
        }
    }

    private void login(boolean administrator) {
        if (token != null) { notifyUser("Előbb jelentkezz ki a jelenlegi fiókodból."); return; }
        if (RetroClient.class.getResource(administrator ? "/assets/admin-approved.png" : "/assets/player-approved.png") != null) {
            loginWithApprovedVisual(administrator);
            return;
        }
        JDialog dialog = dialog(administrator ? "ADMINISZTRÁTORI BELÉPÉS" : "JÁTÉKOS BELÉPÉS",
                administrator ? 700 : 865, administrator ? 584 : 545);
        JPanel area = new JPanel(new BorderLayout(0, 13));
        area.setOpaque(false);

        if (administrator) {
            // A képes fejlécben az X is valódi Swing gomb: nincs kétszeres ablakcím.
            ArcadeArtBanner banner = new ArcadeArtBanner("/assets/login-admin-banner.jpg", 20);
            banner.setPreferredSize(new Dimension(600, 171));
            banner.setLayout(new BorderLayout());
            JPanel closeLine = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 7)); closeLine.setOpaque(false);
            NeonButton close = new NeonButton("×", false).compact();
            close.setPreferredSize(new Dimension(39, 37));
            close.addActionListener(e -> dialog.dispose());
            closeLine.add(close); banner.add(closeLine, BorderLayout.NORTH);
            area.add(banner, BorderLayout.NORTH);
        } else {
            JPanel header = new JPanel(new BorderLayout(10, 0)); header.setOpaque(false);
            JLabel avatar = new JLabel(new MenuIcon("games")); avatar.setPreferredSize(new Dimension(31, 39));
            header.add(avatar, BorderLayout.WEST);
            header.add(label("JÁTÉKOS BELÉPÉS", GREEN, new Font("Segoe UI", Font.BOLD, 24)), BorderLayout.CENTER);
            NeonButton close = new NeonButton("×", false).compact();close.setPreferredSize(new Dimension(47, 37));
            close.addActionListener(e -> dialog.dispose());
            header.add(close, BorderLayout.EAST);
            area.add(header, BorderLayout.NORTH);
        }
        RoundedPanel form = administrator
                ? new RoundedPanel(new Color(8, 32, 38), new Color(39, 145, 122), 25)
                : new LoginSplitPanel();
        form.setLayout(new BorderLayout(14, 0));
        form.setBorder(new EmptyBorder(23, 24, 20, 24));
        JPanel fields = new JPanel(new GridBagLayout()); fields.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx=0;c.gridy=0;c.weightx=1.0;c.fill=GridBagConstraints.HORIZONTAL;
        c.anchor=GridBagConstraints.NORTHWEST;
        c.insets=new Insets(0,0,5,0);
        JTextField email = input(25);
        email.putClientProperty("placeholder", "E-mail-cím megadása…");
        JPasswordField pass = passwordInput();
        if (!administrator) {
            c.insets=new Insets(0,0,15,0);
            fields.add(label("JÁTÉKOSFIÓK  //  BELÉPÉS", GREEN,
                    new Font("Segoe UI",Font.BOLD,17)),c);
            c.gridy++;c.insets=new Insets(0,0,5,0);
        }
        JLabel mailLabel=label("E-MAIL-CÍM",WHITE,new Font("Segoe UI",Font.BOLD,13));
        mailLabel.setIcon(new MenuIcon("mail"));mailLabel.setIconTextGap(9);
        fields.add(mailLabel,c);
        c.gridy++;c.insets=new Insets(0,0,18,0);fields.add(loginInputBox(email,"mail"),c);
        c.gridy++;c.insets=new Insets(0,0,5,0);
        JLabel passwordLabel=label("JELSZÓ",WHITE,new Font("Segoe UI",Font.BOLD,13));
        passwordLabel.setIcon(new MenuIcon("shield"));passwordLabel.setIconTextGap(9);
        fields.add(passwordLabel,c);
        c.gridy++;c.insets=new Insets(0,0,14,0);
        JPanel passWrapper=loginInputBox(pass,"shield");
        NeonButton eye=new NeonButton("",false).compact();
        eye.setIcon(new MenuIcon("eye"));
        eye.setPreferredSize(new Dimension(35,31));
        eye.setToolTipText("Jelszó megjelenítése / elrejtése");
        passWrapper.add(eye,BorderLayout.EAST);
        fields.add(passWrapper,c);
        JCheckBox reveal = new JCheckBox("Jelszó megjelenítése");
        reveal.setOpaque(false); reveal.setForeground(MUTED);reveal.setFont(UI_FONT);
        char echo = pass.getEchoChar();
        reveal.addActionListener(e -> pass.setEchoChar(reveal.isSelected() ? (char) 0 : echo));
        eye.addActionListener(e -> reveal.doClick());
        c.gridy++;c.insets=new Insets(0,0,17,0);fields.add(reveal,c);
        JPanel loginActions = new JPanel(new FlowLayout(administrator ? FlowLayout.CENTER : FlowLayout.LEFT, 9, 0));
        loginActions.setOpaque(false);
        NeonButton submit = new NeonButton(administrator ? "ADMIN BELÉPÉS" : "BELÉPÉS", true);
        submit.setIcon(new MenuIcon("games"));submit.setIconTextGap(13);
        submit.setPreferredSize(new Dimension(administrator ? 370 : 225, 47));
        loginActions.add(submit);
        c.gridy++;c.insets=new Insets(0,0,0,0);c.fill=GridBagConstraints.NONE;c.anchor=GridBagConstraints.WEST;
        fields.add(loginActions,c);
        c.gridy++;c.weighty=1.0;c.fill=GridBagConstraints.BOTH;
        fields.add(new JPanel(){ {setOpaque(false);} },c);
        form.add(fields, BorderLayout.CENTER);
        if (administrator) {
            JPanel versionRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 13, 0));
            versionRow.setOpaque(false);
            versionRow.add(label("────────", GREEN2, new Font("Consolas", Font.PLAIN, 12)));
            versionRow.add(label("RETRO CONTROL v" + APP_VERSION, MUTED,
                    new Font("Consolas", Font.BOLD, 11)));
            versionRow.add(label("────────", GREEN2, new Font("Consolas", Font.PLAIN, 12)));
            form.add(versionRow, BorderLayout.SOUTH);
        }
        if (!administrator) {
            JPanel reservePicture = new JPanel(); reservePicture.setOpaque(false);
            reservePicture.setPreferredSize(new Dimension(295, 308));
            form.add(reservePicture, BorderLayout.EAST);
        }
        area.add(form, BorderLayout.CENTER);
        submit.addActionListener(e -> {
            if (email.getText().trim().isEmpty() || pass.getPassword().length == 0) {
                notifyUser("Add meg az e-mail-címet és a jelszót."); return;
            }
            char[] pwd = pass.getPassword();
            String body = "{\"email\":\"" + Json.escape(email.getText().trim())
                    + "\",\"password\":\"" + Json.escape(new String(pwd)) + "\"}";
            Arrays.fill(pwd, '\0');
            pass.setText("");
            String endpoint = administrator ? "/admin/login" : "/login";
            submit.setEnabled(false);
            task("BELÉPÉS ELLENŐRZÉSE...", () -> api.request("POST", endpoint, body, null), response -> {
                Map<String, Object> result = map(response);
                String accessToken = str(result.get("token"));
                if (accessToken.isBlank() || "–".equals(accessToken)) {
                    submit.setEnabled(true); error("A szerver nem adott hozzáférési tokent."); return;
                }
                token = accessToken;
                role = administrator ? "admin" : "player";
                Map<String, Object> user = map(result.get("user"));
                identity.setText((administrator ? "ADMIN: " : "JÁTÉKOS: ") + str(user.get("name")));
                identity.setForeground(administrator ? GOLD : GREEN);
                dialog.dispose();
                resetAdminNotifications();
                refreshAccess();
                openCatalog();
                if (administrator) {
                    notificationPoll.start();
                    checkAdminNotifications();
                }
                status.setText("✓ Sikeres " + (administrator ? "adminisztrátori" : "játékos") + " bejelentkezés");
                loadGames(1);
            }, () -> submit.setEnabled(true), cause -> {
                if (cause instanceof Api.RateLimitException limit) {
                    startLoginCooldown(submit, limit.seconds);
                }
            });
        });
        dialog.getRootPane().setDefaultButton(submit);
        dialog.setContentPane(wrapDialog(dialog, area));
        showDimmedDialog(dialog);
    }

    /** A mintaképeken szereplő sötétített háttér a valódi modalitás mellett. */
    private void showDimmedDialog(JDialog window) {
        Component oldGlass = getGlassPane();
        JComponent scrim = new JComponent() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setColor(new Color(1, 8, 15, 116));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.dispose();
            }
        };
        scrim.setOpaque(false);
        setGlassPane(scrim);
        scrim.setVisible(true);
        try { window.setVisible(true); }
        finally { scrim.setVisible(false); setGlassPane(oldGlass); }
    }

    // A helyes jelszoval belepo jatekos nem zarhato ki a korabbi hibak miatt.
    // A backend csak a TOVABBI rossz jelszavas probalkozasokat varakoztatja.
    private void startLoginCooldown(NeonButton submit, int seconds) {
        submit.setEnabled(true);
        status.setText("⚠ Sok hibás jelszó. Helyes adatokkal azonnal beléphetsz; "
                + "újabb hibás próbához várj " + Math.max(1, seconds) + " másodpercet.");
    }

    /** Egységes kilépési megerősítés a bal oldali menühöz és az ablak X gombjához. */
    private void confirmExit() {
        JDialog confirmation = dialog("KILÉPÉS MEGERŐSÍTÉSE", 500, 205);
        JPanel content = new JPanel(new BorderLayout(0, 18));
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(10, 4, 0, 4));
        content.add(label("Biztosan ki szeretnél lépni az alkalmazásból?", WHITE,
                new Font("Segoe UI", Font.BOLD, 15)), BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        NeonButton cancel = new NeonButton("MÉGSE", false);
        cancel.setPreferredSize(new Dimension(115, 39));
        cancel.addActionListener(e -> confirmation.dispose());
        NeonButton confirm = new NeonButton("KILÉPÉS", false).softDangerStyle();
        confirm.setPreferredSize(new Dimension(125, 39));
        confirm.addActionListener(e -> {
            confirmation.dispose();
            notificationPoll.stop();
            notificationFlash.stop();
            if (notificationToast != null) notificationToast.dispose();
            dispose();
            System.exit(0);
        });
        actions.add(cancel);
        actions.add(confirm);
        content.add(actions, BorderLayout.SOUTH);
        confirmation.setContentPane(wrapDialog(confirmation, content));
        confirmation.getRootPane().setDefaultButton(cancel);
        confirmation.setVisible(true);
    }

    private void logout() {
        if (token == null) return;
        String oldToken = token;
        String endpoint = "admin".equals(role) ? "/admin/logout" : "/logout";
        task("KIJELENTKEZÉS...", () -> api.request("POST", endpoint, "{}", oldToken), response -> {
            notificationPoll.stop();
            resetAdminNotifications();
            token = null; role = "guest";
            identity.setText("VENDÉG MÓD"); identity.setForeground(MUTED);
            refreshAccess();
            openCatalog();
            status.setText("✓ Kijelentkezés: a hozzáférési token visszavonva");
        });
    }

    private Map<String, Object> selectedGame() {
        int viewIndex = table.getSelectedRow();
        int idx = viewIndex < 0 ? -1 : table.convertRowIndexToModel(viewIndex);
        if (idx < 0 || idx >= rows.size()) { notifyUser("Előbb válassz egy játékot a listából."); return null; }
        return rows.get(idx);
    }

    private void showDetails() {
        if ("admin".equals(role)) { editGame(); return; }
        Map<String, Object> selected = selectedGame();
        if (selected == null) return;
        String resource = ("admin".equals(role) ? "/admin/games/" : "/games/") + selected.get("id");
        task("JÁTÉKADATLAP BETÖLTÉSE...", () -> api.request("GET", resource, null, "admin".equals(role) ? token : null), response -> {
            Map<String, Object> game = map(map(response).get("data"));
            showArcadeDetails(game);
        });
    }

    /** Külön, lekerekített, saját rajzolású játékadatlap. Nincs világos natív görgetősáv. */
    private void showArcadeDetails(Map<String, Object> game) {
        JDialog d = new JDialog(this, "JÁTÉK ADATLAP", Dialog.ModalityType.APPLICATION_MODAL);
        d.setUndecorated(true);
        d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        d.setSize(840, 605);
        d.setMinimumSize(new Dimension(750, 540));
        d.setLocationRelativeTo(this);

        ArcadeDetailBackground canvas = new ArcadeDetailBackground();
        canvas.setLayout(new BorderLayout(0, 15));
        canvas.setBorder(new EmptyBorder(26, 30, 25, 30));
        d.setContentPane(canvas);
        // Opaque native detail dialog: same anti-ghosting fix as all other dialogs.
        d.setBackground(BG);
        d.getRootPane().setBackground(BG);
        d.getRootPane().setOpaque(true);
        canvas.setBackground(BG);
        canvas.setOpaque(true);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setOpaque(false);
        JPanel titleStack = new JPanel();
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        titleStack.setOpaque(false);
        JLabel kicker = label("◈  ARCADE COLLECTION   /   JÁTÉK #" + str(game.get("id")), GOLD,
                new Font("Consolas", Font.BOLD, 12));
        kicker.setAlignmentX(Component.LEFT_ALIGNMENT);
        titleStack.add(kicker);
        titleStack.add(Box.createVerticalStrut(9));
        JTextArea gameTitle = new JTextArea(str(game.get("title")));
        gameTitle.setEditable(false);
        gameTitle.setFocusable(false);
        gameTitle.setOpaque(false);
        gameTitle.setForeground(GREEN);
        gameTitle.setFont(new Font("Segoe UI", Font.BOLD, 27));
        gameTitle.setLineWrap(true);
        gameTitle.setWrapStyleWord(true);
        gameTitle.setRows(2);
        gameTitle.setBorder(null);
        gameTitle.setMaximumSize(new Dimension(Integer.MAX_VALUE, 78));
        gameTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        titleStack.add(gameTitle);
        header.add(titleStack, BorderLayout.CENTER);

        JPanel actions = new JPanel(); actions.setOpaque(false);
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        NeonButton closeTop = new NeonButton("✕  BEZÁRÁS", false);
        closeTop.addActionListener(e -> d.dispose());
        closeTop.setAlignmentX(Component.RIGHT_ALIGNMENT);
        actions.add(closeTop);
        actions.add(Box.createVerticalStrut(17));
        boolean available = Boolean.TRUE.equals(game.get("is_available"));
        JLabel availability = label(available ? "●  ELÉRHETŐ" : "●  KIKÖLCSÖNÖZVE",
                available ? GREEN : GOLD, new Font("Segoe UI", Font.BOLD, 13));
        availability.setAlignmentX(Component.RIGHT_ALIGNMENT);
        actions.add(availability);
        header.add(actions, BorderLayout.EAST);
        canvas.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setOpaque(false);
        JPanel metadata = new JPanel(new GridLayout(1, 4, 11, 0)); metadata.setOpaque(false);
        metadata.setPreferredSize(new Dimension(1, 86));
        metadata.add(detailField("MŰFAJ", game.get("genre")));
        metadata.add(detailField("PLATFORM", game.get("platform")));
        metadata.add(detailField("MEGJELENÉS", game.get("release_year")));
        metadata.add(detailField("KIADÓ", game.get("publisher")));
        body.add(metadata, BorderLayout.NORTH);

        JPanel descriptions = new JPanel(new GridLayout(1, 2, 13, 0));
        descriptions.setOpaque(false);
        descriptions.add(detailLongField("✦  JÁTÉK LEÍRÁSA", game.get("description")));
        descriptions.add(detailLongField("▣  MINIMUM GÉPIGÉNY", game.get("minimum_requirements")));
        body.add(descriptions, BorderLayout.CENTER);
        canvas.add(body, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout()); bottom.setOpaque(false);
        bottom.add(label("Készítette: Farkas Tamás  •  RETRO CONTROL v" + APP_VERSION, MUTED,
                new Font("Consolas", Font.PLAIN, 11)), BorderLayout.WEST);
        NeonButton dismiss = new NeonButton("↩  VISSZA A JÁTÉKLISTÁHOZ", true);
        dismiss.addActionListener(e -> d.dispose());
        bottom.add(dismiss, BorderLayout.EAST);
        canvas.add(bottom, BorderLayout.SOUTH);

        // A keret nélküli ablak a felső fejlécen húzható.
        MouseAdapter drag = new MouseAdapter() {
            private Point start;
            @Override public void mousePressed(MouseEvent e) { start = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                if (start == null) return;
                Point screen = e.getLocationOnScreen();
                d.setLocation(screen.x - start.x, screen.y - start.y);
            }
        };
        header.addMouseListener(drag);
        header.addMouseMotionListener(drag);
        kicker.addMouseListener(drag);
        kicker.addMouseMotionListener(drag);
        d.setVisible(true);
    }

    private static JPanel detailField(String heading, Object value) {
        RoundedPanel card = new RoundedPanel(new Color(11, 43, 49));
        card.setLayout(new BorderLayout(0, 9));
        card.setBorder(new EmptyBorder(15, 16, 15, 12));
        card.add(label(heading, MUTED, new Font("Segoe UI", Font.BOLD, 11)), BorderLayout.NORTH);
        String display = str(value);
        JLabel data = label(display, WHITE, new Font("Segoe UI", Font.BOLD, 16));
        data.setToolTipText(display);
        card.add(data, BorderLayout.CENTER);
        return card;
    }

    private static JPanel detailLongField(String heading, Object value) {
        RoundedPanel card = new RoundedPanel(new Color(9, 35, 43));
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(new EmptyBorder(18, 18, 19, 18));
        card.add(label(heading, GREEN, new Font("Segoe UI", Font.BOLD, 14)), BorderLayout.NORTH);
        JTextArea text = new JTextArea(str(value));
        text.setFont(new Font("Segoe UI", Font.PLAIN, 15));
        text.setForeground(WHITE);
        text.setBackground(new Color(9, 35, 43));
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setEditable(false);
        text.setFocusable(true);
        text.setCaretPosition(0);
        text.setBorder(new EmptyBorder(5, 2, 6, 6));
        JScrollPane scroll = new JScrollPane(text,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setBackground(new Color(9, 35, 43));
        scroll.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() {
                thumbColor = new Color(25, 108, 98);
                trackColor = new Color(9, 35, 43);
            }
            @Override protected JButton createDecreaseButton(int orientation) { return zeroButton(); }
            @Override protected JButton createIncreaseButton(int orientation) { return zeroButton(); }
            private JButton zeroButton() {
                JButton b = new JButton(); b.setPreferredSize(new Dimension(0, 0));
                b.setMinimumSize(new Dimension(0, 0)); return b;
            }
        });
        scroll.getVerticalScrollBar().setUnitIncrement(15);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private static final class ArcadeDetailBackground extends JPanel {
        ArcadeDetailBackground() { setOpaque(false); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth()-1, h = getHeight()-1;
            RoundRectangle2D border = new RoundRectangle2D.Double(0, 0, w, h, 30, 30);
            d.setPaint(new GradientPaint(0, 0, new Color(8, 37, 43), w, h, new Color(5, 19, 28)));
            d.fill(border);
            d.setColor(new Color(57, 216, 165, 145));
            d.setStroke(new BasicStroke(1.6f)); d.draw(border);
            d.setPaint(new GradientPaint(0, 0, new Color(47, 216, 167, 24), w, 180, new Color(0, 0, 0, 0)));
            d.fillRoundRect(2, 2, w-3, 175, 28, 28);
            d.dispose();
            super.paintComponent(g);
        }
    }

    private void borrow() {
        if (!"player".equals(role)) { notifyUser("Kölcsönzéshez játékosként kell belépned."); return; }
        Map<String, Object> selected = selectedGame();
        if (selected == null) return;
        if (!Boolean.TRUE.equals(selected.get("is_available"))) {
            notifyUser("Ez a játék most nem foglalható."); return;
        }
        if (!confirmAction("FOGLALÁS MEGERŐSÍTÉSE", "Lefoglalod 48 órára ezt a játékot?\n" + str(selected.get("title")))) return;
        task("FOGLALÁS RÖGZÍTÉSE...", () -> api.request("POST", "/games/" + selected.get("id") + "/reserve", "{}", token), obj -> {
            notifyUser("Sikeres foglalás: " + str(selected.get("title")) + "\nÁtvétel 48 órán belül, az adminnál.");
            loadGames(currentPage);
        });
    }

    private void showMyReservations() {
        if (!"player".equals(role)) return;
        task("SAJÁT FOGLALÁSOK...", () -> api.request("GET", "/my-reservations", null, token), response -> {
            List<Map<String, Object>> reservations = objects(map(response).get("data"));
            showActionRows("SAJÁT FOGLALÁSAIM", new String[]{"ID", "JÁTÉK", "FOGLALÁS", "HATÁRIDŐ", "ÁLLAPOT"}, reservations,
                new String[]{"id", "game_title", "reserved_at", "expires_at", "status"},
                "×  LEMONDÁS", row -> {
                    if (!"pending".equals(str(row.get("status")))) { notifyUser("Ez a foglalás már nem mondható le."); return; }
                    if (!confirmAction("FOGLALÁS LEMONDÁSA", "Lemondod ezt a foglalást?\n" + str(row.get("game_title")))) return;
                    task("LEMONDÁS...", () -> api.request("POST", "/my-reservations/" + row.get("id") + "/cancel", "{}", token), o -> {
                        notifyUser("A foglalás lemondva."); loadGames(currentPage); showMyReservations();
                    });
                }, null, null);
        });
    }

    private void showMyLoans() {
        if (!"player".equals(role)) return;
        task("SAJÁT KÖLCSÖNZÉSEK...", () -> api.request("GET", "/my-loans", null, token), obj -> {
            List<Map<String, Object>> loans = objects(map(obj).get("data"));
            showRows("SAJÁT KÖLCSÖNZÉSEIM", new String[]{"JÁTÉK", "KÖLCSÖNZÉS", "VISSZAHOZÁS", "ÁLLAPOT"}, loans,
                    new String[]{"game_title", "borrowed_at", "returned_at", "status"});
        });
    }

    private void showUsers() {
        if (!"admin".equals(role)) return;
        task("JÁTÉKOSOK BETÖLTÉSE...", () -> api.request("GET", "/admin/users", null, token), obj -> {
            List<Map<String, Object>> users = objects(map(obj).get("data"));
            showPlayerCards(users);
        });
    }

    /** Élő adatokkal működő, 3 oszlopos játékoskártyák a jóváhagyott látványterv alapján. */
    private void showPlayerCards(List<Map<String, Object>> users) {
        JPanel view = new JPanel(new BorderLayout(0, 11));
        view.setOpaque(false);
        JPanel heading = new JPanel(new BorderLayout(0, 11)); heading.setOpaque(false);
        JPanel titleBar = new JPanel(new BorderLayout(14, 0)); titleBar.setOpaque(false);
        JPanel intro = new JPanel(new BorderLayout(11, 0)); intro.setOpaque(false);
        JLabel graphic = new JLabel(new MenuIcon("users"));
        graphic.setPreferredSize(new Dimension(37, 45));
        intro.add(graphic, BorderLayout.WEST);
        JPanel headingText = new JPanel(); headingText.setOpaque(false);
        headingText.setLayout(new BoxLayout(headingText, BoxLayout.Y_AXIS));
        headingText.add(label("JÁTÉKOSOK / ADMINISZTRÁCIÓ", WHITE,
                new Font("Segoe UI", Font.BOLD, 24)));
        headingText.add(Box.createVerticalStrut(5));
        headingText.add(label("Regisztrált játékosok kezelése, állapotuk és aktivitásuk nyomon követése.",
                MUTED, new Font("Segoe UI", Font.PLAIN, 13)));
        intro.add(headingText, BorderLayout.CENTER);
        titleBar.add(intro, BorderLayout.CENTER);

        long suspendedCount = users.stream().filter(u -> Boolean.TRUE.equals(u.get("is_suspended"))).count();
        long recentCount = 0;
        java.time.Instant cutoff = java.time.Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS);
        for (Map<String, Object> user : users) {
            Object raw = user.get("created_at"); if (raw == null) continue;
            try {
                java.time.Instant stamp = OffsetDateTime.parse(str(raw)).toInstant();
                if (!stamp.isBefore(cutoff)) recentCount++;
            } catch (Exception ignored) { }
        }
        JPanel stats = new JPanel(new GridLayout(1, 4, 9, 0)); stats.setOpaque(false);
        stats.setPreferredSize(new Dimension(560, 72));
        stats.add(playerSummaryTile("ÖSSZES JÁTÉKOS", users.size(), INFO_BLUE));
        stats.add(playerSummaryTile("AKTÍV", users.size() - suspendedCount, GREEN));
        stats.add(playerSummaryTile("LETILTOTT", suspendedCount, ROSE));
        stats.add(playerSummaryTile("ÚJ / 7 NAP", recentCount, new Color(120, 209, 250)));
        titleBar.add(stats, BorderLayout.EAST);
        heading.add(titleBar, BorderLayout.NORTH);

        JTextField query = input(20);
        query.putClientProperty("placeholder", "Gyorskeresés játékosra… (név, e-mail, ID)");
        query.getAccessibleContext().setAccessibleName("Játékosok keresése név, e-mail és azonosító alapján");
        RoundedPanel searchBox = new RoundedPanel(new Color(8, 39, 43), new Color(32, 127, 116), 17);
        searchBox.setBorder(new EmptyBorder(3, 10, 3, 10));
        searchBox.setLayout(new BorderLayout(8, 0));
        searchBox.add(new JLabel(new MenuIcon("search")), BorderLayout.WEST);
        searchBox.add(query, BorderLayout.CENTER);
        JComboBox<String> state = new JComboBox<>(new String[]{"Állapot: Összes", "Aktív", "Letiltott"});
        JComboBox<String> order = new JComboBox<>(new String[]{"Regisztráció: újabb elöl", "Regisztráció: régebbi elöl", "Név szerint"});
        state.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        order.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        state.setBackground(FIELD); state.setForeground(WHITE);
        order.setBackground(FIELD); order.setForeground(WHITE);
        state.setPreferredSize(new Dimension(174, 40));
        order.setPreferredSize(new Dimension(230, 40));
        NeonButton cardsButton = new NeonButton("", true).compact(); cardsButton.setIcon(new MenuIcon("grid")); cardsButton.setPreferredSize(new Dimension(45, 40));
        cardsButton.setToolTipText("Kártyanézet");
        NeonButton listButton = new NeonButton("", false).compact(); listButton.setIcon(new MenuIcon("list")); listButton.setPreferredSize(new Dimension(45, 40));
        listButton.setToolTipText("Listanézet");
        JLabel results = label(users.size() + " REKORD", GREEN, new Font("Segoe UI", Font.BOLD, 12));
        results.setBorder(new EmptyBorder(0, 8, 0, 0));
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); tools.setOpaque(false);
        tools.add(state); tools.add(order); tools.add(cardsButton); tools.add(listButton); tools.add(results);
        JPanel toolbar = new JPanel(new BorderLayout(12, 0)); toolbar.setOpaque(false);
        toolbar.add(searchBox, BorderLayout.CENTER); toolbar.add(tools, BorderLayout.EAST);
        heading.add(toolbar, BorderLayout.SOUTH);
        view.add(heading, BorderLayout.NORTH);

        StretchCardList cards = new StretchCardList();
        JScrollPane scroll = styledScroll(cards);
        scroll.getViewport().setBackground(new Color(8, 28, 35));
        scroll.getVerticalScrollBar().setUnitIncrement(32);
        RoundedPanel container = new RoundedPanel(new Color(8, 32, 39), new Color(33, 117, 110), 21);
        container.setLayout(new BorderLayout());
        container.setBorder(new EmptyBorder(8, 8, 8, 8));
        container.add(scroll, BorderLayout.CENTER);
        view.add(container, BorderLayout.CENTER);

        int[] current = {1}; int[] pageSize = {9}; boolean[] listMode = {false};
        JComboBox<String> perPage = new JComboBox<>(new String[]{"9 / oldal", "12 / oldal", "18 / oldal"});
        perPage.setSelectedIndex(0);
        perPage.setFont(new Font("Segoe UI", Font.BOLD, 11));
        perPage.setBackground(FIELD); perPage.setForeground(WHITE);
        perPage.setPreferredSize(new Dimension(110, 31));
        JPanel pageControls = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0)); pageControls.setOpaque(false);
        JLabel pageText = label("", MUTED, new Font("Segoe UI", Font.PLAIN, 11));
        JPanel footer = new RoundedPanel(new Color(8, 35, 41), LINE, 18);
        footer.setBorder(new EmptyBorder(7, 11, 7, 11));
        footer.setLayout(new BorderLayout(8, 0));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0)); left.setOpaque(false);
        left.add(label("MEGJELENÍTÉS:", MUTED, new Font("Segoe UI", Font.BOLD, 11)));
        left.add(perPage); footer.add(left, BorderLayout.WEST);
        footer.add(pageControls, BorderLayout.CENTER);
        footer.add(pageText, BorderLayout.EAST);
        view.add(footer, BorderLayout.SOUTH);
        final Runnable[] apply = new Runnable[1];
        apply[0] = () -> {
            String needle = normalizedSearch(query.getText());
            String filter = String.valueOf(state.getSelectedItem());
            List<Map<String,Object>> matches = new ArrayList<>();
            for (Map<String,Object> u : users) {
                boolean blocked = Boolean.TRUE.equals(u.get("is_suspended"));
                if (("Aktív".equals(filter) && blocked) || ("Letiltott".equals(filter) && !blocked)) continue;
                String content = normalizedSearch(str(u.get("name")) + " " + str(u.get("email")) + " " + str(u.get("id")));
                if (content.contains(needle)) matches.add(u);
            }
            int selectedSort = order.getSelectedIndex();
            if (selectedSort == 2) matches.sort(Comparator.comparing(u -> normalizedSearch(str(u.get("name")))));
            else {
                matches.sort(Comparator.comparing(u -> str(u.get("created_at"))));
                if (selectedSort == 0) Collections.reverse(matches);
            }
            results.setText(matches.size() + " REKORD");
            int pages = Math.max(1, (matches.size() + pageSize[0] - 1) / pageSize[0]);
            current[0] = Math.max(1, Math.min(current[0], pages));
            int offset = (current[0] - 1) * pageSize[0];
            int end = Math.min(matches.size(), offset + pageSize[0]);
            cards.removeAll();
            int available = scroll.getViewport().getWidth();
            if (available < 100) available = RetroClient.this.getWidth() - 300;
            int perRow = listMode[0] ? 1 : available >= 825 ? 3 : available >= 540 ? 2 : 1;
            int cardHeight = perRow == 3 ? 147 : perRow == 2 ? 140 : 132;
            for (int i = offset; i < end; i += perRow) {
                JPanel line = new JPanel(new GridLayout(1, perRow, 9, 0)); line.setOpaque(false);
                line.setAlignmentX(Component.LEFT_ALIGNMENT);
                line.setPreferredSize(new Dimension(100, cardHeight));
                line.setMaximumSize(new Dimension(Integer.MAX_VALUE, cardHeight));
                for (int j = 0; j < perRow; j++) {
                    if (i + j < end) line.add(playerCard(matches.get(i + j)));
                    else { JPanel blank = new JPanel(); blank.setOpaque(false); line.add(blank); }
                }
                cards.add(line); cards.add(Box.createVerticalStrut(10));
            }
            if (matches.isEmpty()) {
                RoundedPanel empty = new RoundedPanel(new Color(10, 44, 49), LINE, 19);
                empty.setBorder(new EmptyBorder(30, 20, 30, 20));
                empty.add(label("Nincs a keresésnek megfelelő játékos.", MUTED, BOLD));
                empty.setMaximumSize(new Dimension(Integer.MAX_VALUE, 110));
                empty.setAlignmentX(Component.LEFT_ALIGNMENT);
                cards.add(empty);
            }
            pageText.setText(matches.isEmpty() ? "0 rekord" : (offset+1) + "–" + end + " / " + matches.size() + " rekord");
            pageControls.removeAll();
            NeonButton first = new NeonButton("«", false).compact(); first.setPreferredSize(new Dimension(31, 31));
            NeonButton prev = new NeonButton("‹", false).compact(); prev.setPreferredSize(new Dimension(31, 31));
            first.setEnabled(current[0] > 1); prev.setEnabled(current[0] > 1);
            first.addActionListener(e -> { current[0] = 1; apply[0].run(); });
            prev.addActionListener(e -> { current[0]--; apply[0].run(); });
            pageControls.add(first); pageControls.add(prev);
            int from = Math.max(1, Math.min(current[0] - 1, pages - 2));
            int to = Math.min(pages, Math.max(3, from + 2));
            for (int pageIndex = from; pageIndex <= to; pageIndex++) {
                int p = pageIndex;
                NeonButton number = new NeonButton(String.valueOf(p), p == current[0]).compact();
                number.setPreferredSize(new Dimension(32, 31));
                number.addActionListener(e -> { current[0] = p; apply[0].run(); });
                pageControls.add(number);
            }
            NeonButton next = new NeonButton("›", false).compact(); next.setPreferredSize(new Dimension(31, 31));
            NeonButton last = new NeonButton("»", false).compact(); last.setPreferredSize(new Dimension(31, 31));
            next.setEnabled(current[0] < pages); last.setEnabled(current[0] < pages);
            next.addActionListener(e -> { current[0]++; apply[0].run(); });
            last.addActionListener(e -> { current[0] = pages; apply[0].run(); });
            pageControls.add(next); pageControls.add(last);
            pageControls.revalidate(); pageControls.repaint();
            cards.revalidate(); cards.repaint();
            SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(0));
        };
        javax.swing.Timer debounce = new javax.swing.Timer(190, e -> { current[0] = 1; apply[0].run(); });
        debounce.setRepeats(false);
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { debounce.restart(); }
            public void removeUpdate(DocumentEvent e) { debounce.restart(); }
            public void changedUpdate(DocumentEvent e) { debounce.restart(); }
        });
        state.addActionListener(e -> { current[0] = 1; apply[0].run(); });
        order.addActionListener(e -> { current[0] = 1; apply[0].run(); });
        perPage.addActionListener(e -> {
            pageSize[0] = perPage.getSelectedIndex() == 0 ? 9 : perPage.getSelectedIndex() == 1 ? 12 : 18;
            current[0] = 1; apply[0].run();
        });
        cardsButton.addActionListener(e -> { listMode[0] = false; apply[0].run(); });
        listButton.addActionListener(e -> { listMode[0] = true; apply[0].run(); });
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            int lastColumns = -1;
            @Override public void componentResized(ComponentEvent e) {
                int width = scroll.getViewport().getWidth();
                int columns = listMode[0] ? 1 : width >= 825 ? 3 : width >= 540 ? 2 : 1;
                if (columns != lastColumns) { lastColumns = columns; apply[0].run(); }
            }
        });
        apply[0].run();
        showAdminView("users", view);
    }

    private static JPanel playerSummaryTile(String caption, long count, Color tone) {
        RoundedPanel panel = new RoundedPanel(new Color(10, 42, 52),
                new Color(tone.getRed(), tone.getGreen(), tone.getBlue(), 195), 16);
        panel.setLayout(new BorderLayout(7, 0));
        panel.setBorder(new EmptyBorder(8, 10, 8, 10));
        String symbol = caption.startsWith("ÖSSZES") ? "users" : caption.equals("AKTÍV") ? "check"
                : caption.equals("LETILTOTT") ? "cancel" : "calendar";
        JLabel picture = new JLabel(new MenuIcon(symbol));
        picture.setPreferredSize(new Dimension(28, 37));
        panel.add(picture, BorderLayout.WEST);
        JPanel values = new JPanel(new GridLayout(2, 1, 0, 1)); values.setOpaque(false);
        values.add(label(String.valueOf(count), WHITE, new Font("Segoe UI", Font.BOLD, 24)));
        values.add(label(caption, MUTED, new Font("Segoe UI", Font.BOLD, 11)));
        panel.add(values, BorderLayout.CENTER);
        return panel;
    }

    /** Jól olvasható, három szintre osztott játékoskártya – valódi admin műveletekkel. */
    private JPanel playerCard(Map<String, Object> player) {
        boolean suspended = Boolean.TRUE.equals(player.get("is_suspended"));
        Color tone = suspended ? ROSE : GREEN;
        RoundedPanel card = new RoundedPanel(new Color(10, 43, 48),
                new Color(tone.getRed(), tone.getGreen(), tone.getBlue(), suspended ? 190 : 155), 18);
        card.setBorder(new EmptyBorder(10, 12, 9, 12));
        card.setLayout(new BorderLayout(0, 7));

        JPanel top = new JPanel(new BorderLayout(9, 0)); top.setOpaque(false);
        PlayerAvatar avatar = new PlayerAvatar(str(player.get("name")), suspended);
        top.add(avatar, BorderLayout.WEST);
        JPanel text = new JPanel(); text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        String playerName = str(player.get("name"));
        JLabel name = label(playerName, WHITE, new Font("Segoe UI", Font.BOLD, 16));
        name.setToolTipText(playerName);
        JLabel email = label(str(player.get("email")), new Color(195, 234, 237),
                new Font("Segoe UI", Font.PLAIN, 13));
        email.setToolTipText(str(player.get("email")));
        name.setAlignmentX(Component.LEFT_ALIGNMENT); email.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(name); text.add(Box.createVerticalStrut(4)); text.add(email);
        top.add(text, BorderLayout.CENTER);

        RoundedPanel badge = new RoundedPanel(suspended ? new Color(74, 30, 42) : new Color(7, 75, 43), tone, 18);
        badge.setBorder(new EmptyBorder(4, 8, 4, 8));
        badge.setLayout(new BorderLayout());
        JLabel badgeText = label(suspended ? "LETILTOTT" : "AKTÍV", WHITE,
                new Font("Segoe UI", Font.BOLD, 11));
        badgeText.setIcon(new MenuIcon(suspended ? "cancel" : "check"));
        badgeText.setIconTextGap(3);
        badge.add(badgeText, BorderLayout.CENTER);
        JPanel badgeSlot = new JPanel(new BorderLayout()); badgeSlot.setOpaque(false);
        badgeSlot.add(badge, BorderLayout.NORTH);
        top.add(badgeSlot, BorderLayout.EAST);
        card.add(top, BorderLayout.NORTH);

        JPanel meta = new JPanel(new GridLayout(1, 2, 8, 0)); meta.setOpaque(false);
        String reg = compactPlayerDate(player.get("created_at"));
        String seen = compactPlayerDate(player.get("last_seen_at"));
        meta.add(playerMiniInfo("REGISZTRÁLT", reg));
        meta.add(playerMiniInfo("UTOLSÓ AKTIVITÁS", seen));
        card.add(meta, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout()); bottom.setOpaque(false);
        JLabel id = label("JÁTÉKOS  #" + str(player.get("id")),
                new Color(139, 211, 218), new Font("Segoe UI", Font.BOLD, 12));
        bottom.add(id, BorderLayout.WEST);
        NeonButton manage = new NeonButton("KEZELÉS", false).compact();
        manage.setIcon(new MenuIcon("settings"));
        manage.setIconTextGap(6);
        manage.setFont(new Font("Segoe UI", Font.BOLD, 12));
        manage.setPreferredSize(new Dimension(117, 34));
        manage.setToolTipText("Játékos kezelése: fiókállapot, üzenet, előzmények, törlés");
        manage.addActionListener(e -> manageUser(player));
        bottom.add(manage, BorderLayout.EAST);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private static JPanel playerMiniInfo(String title, String value) {
        JPanel p = new JPanel(); p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel l = label(title, new Color(111, 185, 196), new Font("Segoe UI", Font.BOLD, 10));
        JLabel v = label(value, WHITE, new Font("Segoe UI", Font.PLAIN, 12));
        l.setAlignmentX(Component.LEFT_ALIGNMENT); v.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(l); p.add(Box.createVerticalStrut(3)); p.add(v);
        return p;
    }

    private static String compactPlayerDate(Object raw) {
        if (raw == null || str(raw).isBlank()) return "—";
        String formatted = friendlyTableValue("created_at", raw);
        return formatted.length() > 17 ? formatted.substring(0, 17) : formatted;
    }

    /** Élénk monogramos avatar, enyhe neon ragyogással. */
    private static final class PlayerAvatar extends JComponent {
        private final String initials;
        private final boolean blocked;
        PlayerAvatar(String name, boolean blocked) {
            String[] chunks = name == null ? new String[0] : name.trim().split("\\s+");
            String first = chunks.length > 0 && !chunks[0].isEmpty() ? chunks[0].substring(0, 1) : "?";
            String last = chunks.length > 1 ? chunks[chunks.length - 1].substring(0, 1) : "";
            initials = (first + last).toUpperCase(Locale.ROOT);
            this.blocked = blocked;
            setPreferredSize(new Dimension(50, 50));
            setMinimumSize(new Dimension(50, 50));
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color accent = blocked ? ROSE : GREEN;
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 55));
            g.fillOval(0, 0, 50, 50);
            g.setPaint(new GradientPaint(2, 2, blocked ? new Color(107, 31, 58) : new Color(3, 99, 71),
                    48, 48, new Color(3, 42, 53)));
            g.fillOval(3, 3, 44, 44);
            g.setStroke(new BasicStroke(1.7f));
            g.setColor(accent); g.drawOval(3, 3, 44, 44);
            g.setFont(new Font("Segoe UI", Font.BOLD, 16));
            FontMetrics m = g.getFontMetrics();
            g.setColor(WHITE);
            g.drawString(initials, 25 - m.stringWidth(initials) / 2,
                    25 + (m.getAscent() - m.getDescent()) / 2);
            g.dispose();
        }
    }

    private static final class StretchCardList extends JPanel implements Scrollable {
        StretchCardList() { setOpaque(false); setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 25; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(100, visible.height - 70);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }


    /** Kompakt játékos-adatlap: ugyanazok az API-műveletek, egységes kártyás arculattal. */
    private void manageUser(Map<String, Object> user) {
        if (!"admin".equals(role)) return;
        JDialog d = dialog("JÁTÉKOS KEZELÉSE", 715, 488);
        JPanel page = new JPanel(new BorderLayout(0, 13)); page.setOpaque(false);
        boolean banned = Boolean.TRUE.equals(user.get("is_suspended"));
        Color accent = banned ? ROSE : GREEN;
        RoundedPanel top = new RoundedPanel(new Color(9, 48, 52),
                new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),170),22);
        top.setBorder(new EmptyBorder(15, 17, 15, 17));
        top.setLayout(new BorderLayout(12, 0));
        top.add(new PlayerAvatar(str(user.get("name")), banned), BorderLayout.WEST);
        JPanel identityPanel = new JPanel(); identityPanel.setOpaque(false);
        identityPanel.setLayout(new BoxLayout(identityPanel,BoxLayout.Y_AXIS));
        JLabel title = label(str(user.get("name")), WHITE,new Font("Segoe UI",Font.BOLD,23));
        title.setAlignmentX(Component.LEFT_ALIGNMENT); identityPanel.add(title);
        identityPanel.add(Box.createVerticalStrut(5));
        JLabel email = label(str(user.get("email")),MUTED,new Font("Segoe UI",Font.PLAIN,13));
        email.setAlignmentX(Component.LEFT_ALIGNMENT);identityPanel.add(email);
        top.add(identityPanel,BorderLayout.CENTER);
        JLabel badge = label(banned?"⊘  LETILTOTT":"✓  AKTÍV",accent,new Font("Segoe UI",Font.BOLD,13));
        top.add(badge,BorderLayout.EAST);
        page.add(top,BorderLayout.NORTH);
        JPanel main = new JPanel(new BorderLayout(0, 14));main.setOpaque(false);
        JPanel metadata = new JPanel(new GridLayout(1,3,9,0));metadata.setOpaque(false);
        metadata.add(playerMetadataPanel("JÁTÉKOS AZONOSÍTÓ", "#"+str(user.get("id")),INFO_BLUE));
        metadata.add(playerMetadataPanel("REGISZTRÁLT",compactPlayerDate(user.get("created_at")),GOLD));
        metadata.add(playerMetadataPanel("UTOLSÓ AKTIVITÁS",compactPlayerDate(user.get("last_seen_at")),GREEN));
        main.add(metadata,BorderLayout.NORTH);
        RoundedPanel actions = new RoundedPanel(new Color(9, 32, 39),LINE,19);
        actions.setLayout(new BorderLayout(0,12));
        actions.setBorder(new EmptyBorder(14,15,14,15));
        actions.add(label("JÁTÉKOSMŰVELETEK",GREEN,new Font("Segoe UI",Font.BOLD,13)),BorderLayout.NORTH);
        JPanel buttons = new JPanel(new GridLayout(2,2,11,10));buttons.setOpaque(false);
        NeonButton send = new NeonButton("✉  ÜZENET KÜLDÉSE",true).compact();
        send.addActionListener(e->{d.dispose();composeMessage(user);});
        NeonButton conversation = new NeonButton("▤  ÜZENETELŐZMÉNYEK",false).compact();
        conversation.addActionListener(e->{d.dispose();showUserMessages(user);});
        NeonButton ban = new NeonButton(banned?"✓  TILTÁS FELOLDÁSA":"⊘  JÁTÉKOS LETILTÁSA",false).compact();
        if(!banned)ban.softDangerStyle();
        ban.addActionListener(e->{
            d.dispose();
            if (!confirmAction("JÁTÉKOS JOGOSULTSÁG", banned?
                    "Feloldod a játékos tiltását?":"Letiltod a játékos fiókját?")) return;
            String body="{\"is_suspended\":"+(!banned)+"}";
            task("JÁTÉKOS ÁLLAPOT...",()->api.request("PATCH","/admin/users/"+user.get("id")+"/suspension",body,token),o->{
                notifyUser(banned?"A tiltás feloldva.":"A játékos letiltva.");showUsers();
            });
        });
        NeonButton delete = new NeonButton("▤  JÁTÉKOS TÖRLÉSE",false).dangerStyle().compact();
        delete.addActionListener(e->{
            d.dispose();
            if (!confirmAction("FIÓK TÖRLÉSE", "Törlöd a játékost?\nElőzmény esetén a szerver nem engedi.")) return;
            task("FIÓK TÖRLÉSE...",()->api.request("DELETE","/admin/users/"+user.get("id"),"{}",token),o->{
                notifyUser("Játékos törölve.");showUsers();
            });
        });
        for (NeonButton b : new NeonButton[]{send,conversation,ban,delete}) {
            b.setPreferredSize(new Dimension(250,40));buttons.add(b);
        }
        actions.add(buttons,BorderLayout.CENTER);
        actions.add(label("A letiltás visszavonható. A fiók végleges törlése adatkapcsolatok miatt sikertelen lehet.",
                MUTED,new Font("Segoe UI",Font.PLAIN,12)),BorderLayout.SOUTH);
        main.add(actions,BorderLayout.CENTER);
        page.add(main,BorderLayout.CENTER);
        JPanel footer = actionCard();
        NeonButton done = new NeonButton("BEZÁRÁS",false).compact();
        done.addActionListener(e->d.dispose());footer.add(done);
        page.add(footer,BorderLayout.SOUTH);
        d.setContentPane(wrapDialog(d,page));d.setVisible(true);
    }

    private static JPanel playerMetadataPanel(String labelText, String value, Color accent) {
        RoundedPanel tile = new RoundedPanel(new Color(11,42,50),
                new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),175),17);
        tile.setLayout(new GridLayout(2,1,0,3));
        tile.setBorder(new EmptyBorder(10,13,10,13));
        tile.add(label(labelText,MUTED,new Font("Segoe UI",Font.BOLD,11)));
        tile.add(label(value,WHITE,new Font("Segoe UI",Font.BOLD,14)));
        return tile;
    }


    private void composeMessage(Map<String, Object> user) {
        String message=askRichMessage("ÜZENET KÜLDÉSE", "Címzett: "+str(user.get("name")), "");
        if(message==null)return;
        message=message.trim();
        if(message.length()<3 || message.length()>2000){notifyUser("Az üzenet 3–2000 karakter hosszú legyen.");return;}
        String body="{\"body\":"+jstr(message)+"}";
        task("ÜZENET KÜLDÉSE...",()->api.request("POST","/admin/users/"+user.get("id")+"/messages",body,token),o->{
            notifyUser("Üzenet elküldve. A játékos a profilján olvashatja.");
        });
    }

    private void showUserMessages(Map<String, Object> user) {
        if (!"admin".equals(role)) return;
        inboxUserFilter = integer(user.get("id"), 0);
        centerCards.show(centerScreens, "messages");
        markNav("messages");
        loadInbox();
    }

    private void showAdminMessages() {
        if (!"admin".equals(role)) return;
        inboxUserFilter = 0;
        centerCards.show(centerScreens, "messages");
        markNav("messages");
        loadInbox();
    }

    private void openCatalog() {
        centerCards.show(centerScreens, "catalog");
        markNav("games");
        loadGames(1);
    }

    /** Rendes, beépített kétpaneles postaláda a játékarchívum helyén. */
    private JPanel createInbox() {
        RoundedPanel panel = new RoundedPanel(CARD);
        panel.setLayout(new BorderLayout(0, 14));
        panel.setBorder(new EmptyBorder(20, 23, 17, 23));
        JPanel heading = new JPanel(new BorderLayout(10, 5)); heading.setOpaque(false);
        JPanel titles = new JPanel(); titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        titles.add(label("ADMIN POSTALÁDA  /  ÜZENETEK", GREEN, new Font("Segoe UI", Font.BOLD, 22)));
        titles.add(Box.createVerticalStrut(5));
        titles.add(label("Játékosüzenetek • Teljes tartalom • Azonnali válasz", MUTED, UI_FONT));
        heading.add(titles, BorderLayout.WEST);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2)); buttons.setOpaque(false);
        NeonButton back = new NeonButton("◀  JÁTÉKARCHÍVUM", false);
        back.addActionListener(e -> openCatalog());
        NeonButton reload = new NeonButton("↻  FRISSÍTÉS", false);
        reload.addActionListener(e -> loadInbox());
        buttons.add(inboxCount); buttons.add(reload); buttons.add(back);
        heading.add(buttons, BorderLayout.EAST);
        panel.add(heading, BorderLayout.NORTH);

        inboxTable.setFont(UI_FONT); inboxTable.setRowHeight(77);
        inboxTable.setBackground(FIELD); inboxTable.setForeground(WHITE);
        inboxTable.setSelectionBackground(new Color(20, 105, 90));
        inboxTable.setSelectionForeground(WHITE); inboxTable.setGridColor(FIELD);
        inboxTable.setShowGrid(false);
        inboxTable.setIntercellSpacing(new Dimension(0, 0));
        inboxTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        inboxTable.setTableHeader(null);
        inboxTable.setDefaultRenderer(Object.class, new InboxCardRenderer());
        inboxTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showSelectedInboxMessage();
        });
        JScrollPane inboxListScroll = styledScroll(inboxTable);
        inboxListScroll.setBorder(BorderFactory.createEmptyBorder());
        RoundedPanel left = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        left.setLayout(new BorderLayout(0, 10));
        left.setBorder(new EmptyBorder(14, 14, 14, 14));
        JPanel leftHeader = new JPanel(); leftHeader.setOpaque(false);
        leftHeader.setLayout(new BoxLayout(leftHeader, BoxLayout.Y_AXIS));
        JLabel listTitle = label("BEÉRKEZŐ ÜZENETEK", GREEN, BOLD);
        leftHeader.add(listTitle);
        leftHeader.add(Box.createVerticalStrut(9));
        inboxSearch.setToolTipText("Keresés a megjelenített üzenetek között");
        inboxSearch.setMaximumSize(new Dimension(Integer.MAX_VALUE, 39));
        inboxSearch.setAlignmentX(Component.LEFT_ALIGNMENT);
        leftHeader.add(inboxSearch);
        left.add(leftHeader, BorderLayout.NORTH);
        left.add(inboxListScroll, BorderLayout.CENTER);
        inboxSorter = new TableRowSorter<>(inboxModel);
        inboxTable.setRowSorter(inboxSorter);
        inboxSearch.getDocument().addDocumentListener(new DocumentListener() {
            private void update() { filterInbox(); }
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { update(); }
        });

        RoundedPanel right = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        right.setLayout(new BorderLayout(0, 12));
        right.setBorder(new EmptyBorder(15, 19, 13, 19));
        JPanel info = new JPanel(); info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.add(inboxSender); info.add(Box.createVerticalStrut(5));
        info.add(inboxDirection); info.add(Box.createVerticalStrut(5));
        info.add(inboxDate);
        right.add(info, BorderLayout.NORTH);
        inboxBody.setEditable(false); inboxBody.setRows(11);
        inboxBody.setBackground(FIELD);
        JScrollPane contents = styledScroll(inboxBody);
        contents.setBorder(BorderFactory.createEmptyBorder());
        JPanel center = new JPanel(new BorderLayout(0, 9)); center.setOpaque(false);
        center.add(contents, BorderLayout.CENTER);
        JPanel replyPart = new JPanel(new BorderLayout(0, 6)); replyPart.setOpaque(false);
        replyPart.add(label("VÁLASZ A JÁTÉKOSNAK", GREEN, BOLD), BorderLayout.NORTH);
        inboxReply.setRows(3);
        JScrollPane replyScroll = styledScroll(inboxReply);
        replyScroll.setPreferredSize(new Dimension(300, 90));
        replyScroll.setBorder(BorderFactory.createEmptyBorder());
        replyPart.add(replyScroll, BorderLayout.CENTER);
        JPanel replyTools = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        replyTools.setOpaque(false);
        NeonButton richReply = new NeonButton("✎  FORMÁZOTT ÜZENET ÍRÁSA", false);
        richReply.setToolTipText("Félkövér, dőlt szöveg, felsorolás, bekezdések");
        richReply.addActionListener(e -> {
            Map<String, Object> selected = selectedInbox();
            if (selected == null) return;
            String result = askRichMessage("VÁLASZ SZERKESZTÉSE", "Címzett: " + str(selected.get("player_name")), inboxReply.getText());
            if (result != null) inboxReply.setText(result);
        });
        replyTools.add(richReply);
        replyPart.add(replyTools, BorderLayout.SOUTH);
        center.add(replyPart, BorderLayout.SOUTH);
        right.add(center, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0)); actions.setOpaque(false);
        inboxArchive.addActionListener(e -> changeInboxArchive());
        inboxSend.addActionListener(e -> sendInboxReply());
        actions.add(inboxArchive); actions.add(inboxSend);
        right.add(actions, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.42); split.setBorder(BorderFactory.createEmptyBorder());
        split.setBackground(CARD); split.setDividerSize(12);
        split.setUI(new BasicSplitPaneUI() {
            @Override public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override public void paint(Graphics graphics) {
                        graphics.setColor(CARD);
                        graphics.fillRect(0, 0, getWidth(), getHeight());
                        // A lekerekített kártyák között finom, keret nélküli elválasztás. 
                    }
                };
            }
        });
        panel.add(split, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0)); bottom.setOpaque(false);
        inboxArchived.setForeground(MUTED); inboxArchived.setBackground(CARD);
        inboxArchived.setFocusPainted(false);
        inboxArchived.addActionListener(e -> loadInbox());
        bottom.add(inboxArchived);
        bottom.add(label("Teli zöld pont: olvasatlan     Üres kör: olvasott", MUTED, UI_FONT));
        panel.add(bottom, BorderLayout.SOUTH);
        clearInboxSelection();
        return panel;
    }

    /** Egyesített lekerekített névkártyák, saját rajzolású státuszponttal.
     * Nincs hiányzó Unicode-karakter miatt megjelenő üres négyzet.
     */
    private static final class InboxCardRenderer extends JPanel implements javax.swing.table.TableCellRenderer {
        private Map<String, Object> record = Collections.emptyMap();
        private boolean selected;
        InboxCardRenderer() { setOpaque(false); }
        @Override public Component getTableCellRendererComponent(JTable table, Object value,
                            boolean isSelected, boolean hasFocus, int row, int column) {
            record = value instanceof Map<?, ?> ? map(value) : Collections.emptyMap();
            selected = isSelected;
            setToolTipText(str(record.get("player_name")) + " – " + str(record.get("body")));
            return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            if (w < 10) { g.dispose(); return; }
            boolean unread = "user".equals(str(record.get("sender_role"))) && record.get("admin_read_at") == null;
            Color bg = selected ? new Color(20, 102, 91) : unread ? new Color(16, 57, 57) : new Color(13, 43, 49);
            g.setColor(bg);
            g.fillRoundRect(5, 5, w - 10, getHeight() - 10, 18, 18);
            g.setColor(unread ? new Color(45, 136, 117) : new Color(30, 78, 79));
            g.drawRoundRect(5, 5, w - 11, getHeight() - 11, 18, 18);
            g.setColor(unread ? GREEN : new Color(83, 130, 125));
            if (unread) g.fillOval(20, 21, 11, 11);
            else { g.setStroke(new BasicStroke(1.7f)); g.drawOval(20, 21, 11, 11); }
            int usable = Math.max(12, w - 78);
            g.setFont(new Font("Segoe UI", Font.BOLD, 14));
            g.setColor(WHITE);
            g.drawString(clipCellText(g, str(record.get("player_name")), usable), 43, 30);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            g.setColor(unread ? GREEN : MUTED);
            String secondary = "admin".equals(str(record.get("sender_role"))) ? "Admin válasza" : "Játékos üzenete";
            g.drawString(clipCellText(g, secondary + "  •  " + str(record.get("created_at")), usable), 43, 51);
            g.dispose();
        }
        private static String clipCellText(Graphics2D g, String value, int width) {
            if (g.getFontMetrics().stringWidth(value) <= width) return value;
            while (value.length() > 1 && g.getFontMetrics().stringWidth(value + "…") > width)
                value = value.substring(0, value.length() - 1);
            return value + "…";
        }
    }

    private void loadInbox() {
        if (!"admin".equals(role)) return;
        String path = "/admin/messages";
        String query = "?archived=" + (inboxArchived.isSelected() ? "1" : "0");
        if (inboxUserFilter > 0) query += "&user_id=" + inboxUserFilter;
        final String endpoint = path + query;
        task("ÜZENETEK BETÖLTÉSE...", () -> api.request("GET", endpoint, null, token), response -> {
            inboxRows = objects(map(response).get("data"));
            inboxTable.clearSelection();
            inboxModel.setRowCount(0);
            clearInboxSelection();
            for (Map<String, Object> msg : inboxRows) inboxModel.addRow(new Object[]{msg});
            filterInbox();
            // Egy új üzenet attól még nem lesz olvasott, hogy megnyitottuk a postaládát.
            // Csak kifejezett sorválasztáskor jelöljük olvasottnak.
        });
    }

    private void filterInbox() {
        if (inboxSorter == null) return;
        String needle = normalizedSearch(inboxSearch.getText());
        inboxSorter.setRowFilter(needle.isEmpty() ? null : new RowFilter<DefaultTableModel, Integer>() {
            @Override public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> row) {
                for (int i = 0; i < row.getValueCount(); i++) {
                    if (normalizedSearch(String.valueOf(row.getValue(i))).contains(needle)) return true;
                }
                return false;
            }
        });
        inboxCount.setText(inboxTable.getRowCount() + " / " + inboxRows.size() + " ÜZENET");
    }

    private Map<String, Object> selectedInbox() {
        int row = inboxTable.getSelectedRow();
        int at = row < 0 ? -1 : inboxTable.convertRowIndexToModel(row);
        return at >= 0 && at < inboxRows.size() ? inboxRows.get(at) : null;
    }

    private void clearInboxSelection() {
        inboxSender.setText("Válassz ki egy üzenetet");
        inboxDate.setText("A teljes üzenet itt jelenik meg.");
        inboxDirection.setText("");
        inboxBody.setText("");
        inboxReply.setText("");
        inboxSend.setEnabled(false); inboxArchive.setEnabled(false);
    }

    private void showSelectedInboxMessage() {
        Map<String, Object> msg = selectedInbox();
        if (msg == null) { clearInboxSelection(); return; }
        inboxSender.setText(str(msg.get("player_name")));
        inboxDate.setText("Érkezett: " + friendlyTableValue("created_at", msg.get("created_at"))
                + "   •   #" + str(msg.get("id")));
        inboxDirection.setText("admin".equals(msg.get("sender_role"))
                ? "ADMINISZTRÁTOR VÁLASZA" : "JÁTÉKOS ÜZENETE");
        inboxBody.setText(str(msg.get("body"))); inboxBody.setCaretPosition(0);
        inboxSend.setEnabled(true); inboxArchive.setEnabled(true);
        inboxArchive.setText(inboxArchived.isSelected() ? "↶  VISSZAÁLLÍTÁS" : "▣  ARCHIVÁLÁS");
        String id = str(msg.get("id"));
        if ("user".equals(str(msg.get("sender_role"))) && msg.get("admin_read_at") == null && markingRead.add(id)) {
            task("ÜZENET OLVASOTTNAK JELÖLÉSE...",
                    () -> api.request("PATCH", "/admin/messages/" + id + "/read", "{}", token), response -> {
                        markingRead.remove(id);
                        msg.put("admin_read_at", "olvasva");
                        if ("user".equals(str(msg.get("sender_role"))) && unreadMessages > 0) {
                            unreadMessages--;
                            knownUnreadMessages.remove(id);
                            updateNotificationIndicators();
                        }
                        int index = inboxRows.indexOf(msg);
                        if (index >= 0) inboxModel.fireTableRowsUpdated(index, index);
                    }, () -> markingRead.remove(id));
        }
    }

    private void changeInboxArchive() {
        Map<String, Object> msg = selectedInbox();
        if (msg == null) return;
        boolean archive = !inboxArchived.isSelected();
        String action = archive ? "ÜZENET ARCHIVÁLÁSA" : "ÜZENET VISSZAÁLLÍTÁSA";
        if (!confirmAction(action, "Biztosan " + (archive ? "archiválod" : "visszaállítod") + " ezt az üzenetet?")) return;
        inboxArchive.setEnabled(false);
        String body = "{\"archived\":" + archive + "}";
        task(action + "...", () -> api.request("PATCH", "/admin/messages/" + msg.get("id") + "/archive", body, token), response -> loadInbox(),
                () -> inboxArchive.setEnabled(true));
    }

    private void sendInboxReply() {
        Map<String, Object> msg = selectedInbox();
        if (msg == null) return;
        String message = inboxReply.getText().trim();
        if (message.length() < 3 || message.length() > 2000) {
            notifyUser("A válasz 3–2000 karakter hosszú lehet."); return;
        }
        String body = "{\"body\":" + jstr(message) + "}";
        inboxSend.setEnabled(false);
        task("VÁLASZ ELKÜLDÉSE...", () -> api.request("POST", "/admin/users/" + msg.get("user_id") + "/messages", body, token), response -> {
            inboxReply.setText(""); loadInbox();
            notifyUser("A válasz elküldve a játékosnak.");
        }, () -> inboxSend.setEnabled(true));
    }

    private void showSiteVisibility() {
        if (!"admin".equals(role)) return;
        task("WEBOLDAL ÁLLAPOTÁNAK BETÖLTÉSE...", () -> api.request("GET", "/admin/site", null, token), response -> {
            boolean enabled = Boolean.TRUE.equals(map(response).get("public_enabled"));
            JPanel area = new JPanel(new BorderLayout(0, 18)); area.setOpaque(false);
            RoundedPanel card = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
            card.setLayout(new BorderLayout(0, 19));
            card.setBorder(new EmptyBorder(23, 25, 23, 25));
            JPanel top = new JPanel(); top.setOpaque(false);
            top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
            JLabel title = label("WEBOLDAL ELÉRHETŐSÉGE", GREEN, new Font("Segoe UI", Font.BOLD, 22));
            title.setAlignmentX(Component.LEFT_ALIGNMENT); top.add(title);
            top.add(Box.createVerticalStrut(12));
            JLabel state = label(enabled ? "●  NYILVÁNOS – A FOGLALÁS ENGEDÉLYEZETT"
                    : "●  ZÁRVA – A JÁTÉKOSOK NEM FOGLALHATNAK", enabled ? GREEN : GOLD,
                    new Font("Segoe UI", Font.BOLD, 16));
            state.setAlignmentX(Component.LEFT_ALIGNMENT); top.add(state);
            top.add(Box.createVerticalStrut(12));
            JLabel explain = label(enabled
                ? "A játékosok böngészhetik a katalógust és új foglalást hozhatnak létre."
                : "Az adminisztráció továbbra is működik, de új játékosfoglalás nem indítható.",
                MUTED, UI_FONT);
            explain.setAlignmentX(Component.LEFT_ALIGNMENT); top.add(explain);
            card.add(top, BorderLayout.CENTER);
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); actions.setOpaque(false);
            NeonButton change = new NeonButton(enabled ? "WEBOLDAL LEZÁRÁSA" : "WEBOLDAL MEGNYITÁSA", true);
            change.addActionListener(e -> {
                if (!confirmAction("WEBOLDAL ÁLLAPOTÁNAK MÓDOSÍTÁSA",
                    enabled ? "Biztosan lezárod a weboldalt a játékosok előtt?"
                        : "Biztosan újra megnyitod a weboldalt?")) return;
                String body = "{\"public_enabled\":" + (!enabled) + "}";
                task("WEBOLDAL ÁLLAPOTÁNAK FRISSÍTÉSE...", () ->
                    api.request("PATCH", "/admin/site", body, token), result -> {
                        notifyUser(enabled ? "A weboldal lezárva." : "A weboldal ismét nyilvános.");
                        showSiteVisibility();
                    });
            });
            NeonButton refresh = new NeonButton("FRISSÍTÉS", false);
            refresh.addActionListener(e -> showSiteVisibility());
            actions.add(change); actions.add(refresh);
            card.add(actions, BorderLayout.SOUTH);
            area.add(card, BorderLayout.NORTH);
            showAdminView("site", area);
        });
    }


    private void showAdminLoans() {
        if (!"admin".equals(role)) return;
        task("KÖLCSÖNZÉSEK BETÖLTÉSE...", () -> api.request("GET", "/admin/loans", null, token), obj -> {
            List<Map<String, Object>> loans = objects(map(obj).get("data"));
            showActionRows("KÖLCSÖNZÉSEK  /  VISSZAHOZÁS", new String[]{"ID", "JÁTÉK", "JÁTÉKOS", "KÖLCSÖNZÉS", "VISSZAHOZÁS"}, loans,
                new String[]{"id", "game_title", "player_name", "borrowed_at", "returned_at"},
                "VISSZAHOZÁS RÖGZÍTÉSE", r -> {
                    if (r.get("returned_at") != null) { notifyUser("Ez a kölcsönzés már lezárt."); return; }
                    if (!confirmAction("VISSZAHOZÁS", "Visszahozták ezt a játékot?\n" + str(r.get("game_title")))) return;
                    task("VISSZAHOZÁS...", () -> api.request("POST", "/admin/loans/" + r.get("id") + "/return", "{}", token), o -> {
                        notifyUser("A visszahozás rögzítve."); loadGames(currentPage); showAdminLoans();
                    });
                }, null, null);
        });
    }

    private void showAdminReservations() {
        if (!"admin".equals(role)) return;
        unseenReservations.clear();
        updateNotificationIndicators();
        task("FOGLALÁSOK BETÖLTÉSE...", () -> api.request("GET", "/admin/reservations", null, token), response -> {
            List<Map<String, Object>> records = objects(map(response).get("data"));
            showActionRows("FOGLALÁSOK  /  JÁTÉK ÁTADÁSA", new String[]{"ID", "JÁTÉK", "JÁTÉKOS", "FOGLALÁS", "HATÁRIDŐ", "ÁLLAPOT"}, records,
                new String[]{"id", "game_title", "player_name", "reserved_at", "expires_at", "status"},
                "ÁTVÉTEL RÖGZÍTÉSE", row -> {
                    if (!"pending".equals(str(row.get("status")))) { notifyUser("Csak aktív foglalás adható át."); return; }
                    if (!confirmAction("LEMEZ ÁTADÁSA", "A játékos fizikailag átvette a lemezt?\n" + str(row.get("game_title")))) return;
                    task("ÁTVÉTEL RÖGZÍTÉSE...", () -> api.request("POST", "/admin/reservations/" + row.get("id") + "/collect", "{}", token), o -> {
                        notifyUser("Az átvétel kész. A kölcsönzés aktív."); loadGames(currentPage); showAdminReservations();
                    });
                }, "FOGLALÁS LEMONDÁSA", row -> {
                    if (!"pending".equals(str(row.get("status")))) { notifyUser("Ez a foglalás már lezárt."); return; }
                    if (!confirmAction("FOGLALÁS TÖRLÉSE", "Biztosan lemondod ezt a foglalást?\n" + str(row.get("game_title")))) return;
                    task("FOGLALÁS LEMONDÁSA...", () -> api.request("POST", "/admin/reservations/" + row.get("id") + "/cancel", "{}", token), o -> {
                        notifyUser("Foglalás lemondva."); loadGames(currentPage); showAdminReservations();
                    });
                });
        });
    }

    /** Kétoszlopos, teljesen sötét arcade szerkesztő; nincs több natív fehér Swing panel. */
    private void editGame() {
        if (!"admin".equals(role)) return;
        Map<String, Object> selected = selectedGame();
        if (selected == null) return;
        editGameById(selected.get("id"));
    }

    private void editGameById(Object gameId) {
        if (!"admin".equals(role)) return;
        task("ADATLAP BETÖLTÉSE...", () -> api.request("GET", "/admin/games/" + gameId, null, token), o -> {
            Map<String, Object> game = map(map(o).get("data"));
            JPanel panel = new JPanel(new BorderLayout(0, 16)); panel.setOpaque(false);
            JPanel heading = new JPanel(); heading.setOpaque(false);
            heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
            heading.add(label("Játékadatok szerkesztése", WHITE, new Font("Segoe UI", Font.BOLD, 25)));
            heading.add(Box.createVerticalStrut(4));
            heading.add(label("REKORD #" + str(game.get("id")) + "   •   ADATLAP ÉS KÉSZLETKEZELÉS", MUTED, UI_FONT));
            heading.add(Box.createVerticalStrut(8));
            heading.add(label(Boolean.FALSE.equals(game.get("is_active")) ? "●  INAKTÍV JÁTÉK" : "●  AKTÍV JÁTÉK", GREEN, BOLD));
            panel.add(heading, BorderLayout.NORTH);

            JTextField title = input(25), genre = input(22), platform = input(22), year = input(10), publisher = input(22);
            JTextField steamUrl = input(30);
            steamUrl.setToolTipText("Steam Store vagy SteamDB HTTPS-hivatkozás. Üresen is hagyható.");
            JTextArea description = textArea(5), requirements = textArea(5);
            title.setText(valueOrBlank(game.get("title")));
            genre.setText(valueOrBlank(game.get("genre")));
            platform.setText(valueOrBlank(game.get("platform")));
            year.setText(valueOrBlank(game.get("release_year")));
            publisher.setText(valueOrBlank(game.get("publisher")));
            steamUrl.setText(valueOrBlank(game.get("steam_url")));
            description.setText(valueOrBlank(game.get("description")));
            requirements.setText(valueOrBlank(game.get("minimum_requirements")));

            // Átlátható, kétlapos szerkesztő: nincs hosszú, a gombsorra lecsúszó űrlap.
            JPanel columns = new JPanel(new GridLayout(1, 2, 18, 0)); columns.setOpaque(false);
            JPanel left = formBody(), right = formBody();
            fieldRow(left, "JÁTÉK CÍME *", title);
            fieldRow(left, "MŰFAJ", genre);
            fieldRow(left, "KIADÓ", publisher);
            fieldRow(right, "PLATFORM", platform);
            fieldRow(right, "MEGJELENÉS ÉVE", year);
            fieldRow(right, "STEAM / STEAMDB LINK (HTTPS)", steamUrl);
            RoundedPanel leftCard = new RoundedPanel(new Color(9, 31, 38), LINE, 20);
            leftCard.setLayout(new BorderLayout()); leftCard.setBorder(new EmptyBorder(15, 15, 3, 15));
            leftCard.add(left, BorderLayout.CENTER);
            RoundedPanel rightCard = new RoundedPanel(new Color(9, 31, 38), LINE, 20);
            rightCard.setLayout(new BorderLayout()); rightCard.setBorder(new EmptyBorder(15, 15, 3, 15));
            rightCard.add(right, BorderLayout.CENTER);
            columns.add(leftCard); columns.add(rightCard);

            JPanel descriptionColumns = new JPanel(new GridLayout(1, 2, 18, 0)); descriptionColumns.setOpaque(false);
            JPanel textL = formBody(), textR = formBody();
            fieldRow(textL, "JÁTÉK LEÍRÁSA", styledScroll(description));
            fieldRow(textR, "MINIMUM GÉPIGÉNY", styledScroll(requirements));
            RoundedPanel descCard = new RoundedPanel(new Color(9, 31, 38), LINE, 20);
            descCard.setLayout(new BorderLayout()); descCard.setBorder(new EmptyBorder(16, 15, 8, 15));
            descCard.add(textL, BorderLayout.CENTER);
            RoundedPanel reqCard = new RoundedPanel(new Color(9, 31, 38), LINE, 20);
            reqCard.setLayout(new BorderLayout()); reqCard.setBorder(new EmptyBorder(16, 15, 8, 15));
            reqCard.add(textR, BorderLayout.CENTER);
            descriptionColumns.add(descCard); descriptionColumns.add(reqCard);

            JPanel editorContent = new JPanel(new BorderLayout(0, 12)); editorContent.setOpaque(false);
            JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); tabRow.setOpaque(false);
            NavButton basics = new NavButton("Alapadatok", "games", true);
            NavButton more = new NavButton("Leírás és gépigény", "loan", true);
            tabRow.add(basics); tabRow.add(more);
            editorContent.add(tabRow, BorderLayout.NORTH);
            CardLayout editorLayout = new CardLayout();
            JPanel pages = new JPanel(editorLayout); pages.setOpaque(false);
            JPanel basicsPage = new JPanel(new BorderLayout(0, 12)); basicsPage.setOpaque(false);
            basicsPage.add(columns, BorderLayout.NORTH);
            JLabel basicsHint = label("* A cím kötelező. A Steam-link a mentés után a weboldalon is megjelenik.",
                    MUTED, new Font("Segoe UI", Font.PLAIN, 12));
            basicsHint.setBorder(new EmptyBorder(10, 4, 0, 0));
            basicsPage.add(basicsHint, BorderLayout.CENTER);
            JPanel morePage = new JPanel(new BorderLayout(0, 10)); morePage.setOpaque(false);
            morePage.add(descriptionColumns, BorderLayout.NORTH);
            JLabel moreHint = label("A leírás és a gépigény opcionális. A változásokat lent tudod menteni.",
                    MUTED, new Font("Segoe UI", Font.PLAIN, 12));
            moreHint.setBorder(new EmptyBorder(10, 4, 0, 0));
            morePage.add(moreHint, BorderLayout.CENTER);
            pages.add(styledScroll(basicsPage), "basics");
            pages.add(styledScroll(morePage), "more");
            basics.setSelected(true);
            basics.addActionListener(e -> {
                basics.setSelected(true); more.setSelected(false);
                editorLayout.show(pages, "basics");
            });
            more.addActionListener(e -> {
                basics.setSelected(false); more.setSelected(true);
                editorLayout.show(pages, "more");
            });
            editorContent.add(pages, BorderLayout.CENTER);
            panel.add(editorContent, BorderLayout.CENTER);

            NeonButton active = new NeonButton(Boolean.FALSE.equals(game.get("is_active"))
                    ? "↶  AKTIVÁLÁS" : "⊘  INAKTIVÁLÁS", false);
            active.addActionListener(e -> toggleGameActive(game));
            NeonButton remove = new NeonButton("×  JÁTÉK KIVONÁSA", false);
            remove.setToolTipText("A játék inaktív lesz, de minden korábbi foglalás és kölcsönzés megmarad.");
            remove.addActionListener(e -> {
                if (!confirmAction("JÁTÉK KIVONÁSA", "Kivonod a játékot a kínálatból?\n"
                        + str(game.get("title")) + "\nAz előzmények nem törlődnek.")) return;
                task("JÁTÉK KIVONÁSA...", () -> api.request("DELETE", "/admin/games/" + game.get("id"), "{}", token), result -> {
                    openCatalog();
                    notifyUser("A játék biztonságosan inaktiválva, az előzmények megmaradtak.");
                    loadGames(currentPage);
                });
            });
            NeonButton cancel = new NeonButton("MÉGSEM", false);
            cancel.addActionListener(e -> openCatalog());
            NeonButton save = new NeonButton("✓  MÓDOSÍTÁSOK MENTÉSE", true);
            save.addActionListener(e -> {
                if (title.getText().trim().isEmpty()) { notifyUser("A cím kötelező."); return; }
                if (!year.getText().trim().isEmpty()) {
                    try {
                        int y = Integer.parseInt(year.getText().trim());
                        if (y < 1970 || y > 2100) throw new NumberFormatException();
                    } catch (NumberFormatException err) { notifyUser("Az évszám 1970 és 2100 közötti lehet."); return; }
                }
                if (!validSteamUrl(steamUrl.getText())) {
                    notifyUser("A Steam-link legyen HTTPS-cím a store.steampowered.com vagy steamdb.info oldalról.");
                    return;
                }
                String body = "{\"title\":" + jstr(title.getText())
                    + ",\"genre\":" + jnullable(genre.getText())
                    + ",\"platform\":" + jnullable(platform.getText())
                    + ",\"release_year\":" + (year.getText().trim().isEmpty() ? "null" : year.getText().trim())
                    + ",\"publisher\":" + jnullable(publisher.getText())
                    + ",\"description\":" + jnullable(description.getText())
                    + ",\"minimum_requirements\":" + jnullable(requirements.getText())
                    + ",\"steam_url\":" + jnullable(steamUrl.getText()) + "}";
                save.setEnabled(false);
                task("JÁTÉK MENTÉSE...", () -> api.request("PUT", "/admin/games/" + game.get("id"), body, token), response -> {
                    openCatalog(); notifyUser("A játék adatai frissítve."); loadGames(currentPage);
                }, () -> save.setEnabled(true));
            });
            // A végleges törlés SZÁNDÉKOSAN külön művelet az inaktiválástól.
            NeonButton permanent = new NeonButton("×  VÉGLEGES TÖRLÉS", false).dangerStyle();
            permanent.setToolTipText("Csak kapcsolódó foglalás, kölcsönzés és más rekord nélkül engedélyezett.");
            permanent.addActionListener(e -> {
                // Egyetlen kompakt, jól olvasható megerősítés; az azonosítót nem kell begépelni.
                if (!confirmPermanentGameDeletion(game)) return;
                String body = "{\"confirmation\":\"DELETE\"}";
                permanent.setEnabled(false);
                task("JÁTÉK VÉGLEGES TÖRLÉSE...",
                    () -> api.request("DELETE", "/admin/games/" + game.get("id") + "/permanent", body, token),
                    result -> {
                        openCatalog();
                        notifyUser("A játék véglegesen törölve az adatbázisból.");
                        loadGames(currentPage);
                    }, () -> permanent.setEnabled(true));
            });
            RoundedPanel footer = new RoundedPanel(new Color(9, 31, 38), LINE, 19);
            footer.setLayout(new BorderLayout(0, 8));
            footer.setBorder(new EmptyBorder(10, 13, 12, 13));
            JPanel primary = new JPanel(new GridLayout(1, 3, 9, 0)); primary.setOpaque(false);
            primary.add(active); primary.add(cancel); primary.add(save);
            footer.add(primary, BorderLayout.NORTH);
            JPanel destructive = new JPanel(new GridLayout(1, 2, 9, 0)); destructive.setOpaque(false);
            destructive.add(remove); destructive.add(permanent);
            footer.add(destructive, BorderLayout.CENTER);
            panel.add(footer, BorderLayout.SOUTH);
            showAdminView("games", panel);
        });
    }

    /** Állandóan látható gombok a katalógusban; kijelölt játék nélkül semmi nem törölhető. */
    private void updateCatalogActions() {
        boolean admin = "admin".equals(role) && token != null;
        int view = table.getSelectedRow();
        int idx = view < 0 ? -1 : table.convertRowIndexToModel(view);
        boolean selected = admin && idx >= 0 && idx < rows.size();
        for (NeonButton b : new NeonButton[]{catalogEdit, catalogActive, catalogWithdraw, catalogDelete}) {
            b.setEnabled(selected);
        }
        catalogNew.setEnabled(admin);
        catalogRefresh.setEnabled(true);
        if (selected) {
            Map<String, Object> g = rows.get(idx);
            catalogActive.setText(Boolean.FALSE.equals(g.get("is_active"))
                    ? "JÁTÉK AKTIVÁLÁSA" : "JÁTÉK INAKTIVÁLÁSA");
        } else {
            catalogActive.setText("AKTIVÁLÁS / INAKTIVÁLÁS");
        }
    }

    private void withdrawSelectedGame() {
        if (!"admin".equals(role)) return;
        Map<String,Object> game = selectedGame();
        if (game == null) return;
        if (!confirmAction("JÁTÉK KIVONÁSA", "Kivonod a játékot a kínálatból?\n"
                + str(game.get("title")) + "\nA kölcsönzési előzmények megmaradnak.")) return;
        task("JÁTÉK KIVONÁSA...", () -> api.request("DELETE", "/admin/games/" + game.get("id"), "{}", token), result -> {
            notifyUser("A játék inaktiválva, a korábbi adatok megmaradtak.");
            openCatalog(); loadGames(currentPage);
        });
    }

    private void deleteSelectedGamePermanently() {
        if (!"admin".equals(role)) return;
        Map<String,Object> game = selectedGame();
        if (game == null) return;
        if (!confirmPermanentGameDeletion(game)) return;
        catalogDelete.setEnabled(false);
        task("JÁTÉK VÉGLEGES TÖRLÉSE...", () -> api.request("DELETE",
                "/admin/games/" + game.get("id") + "/permanent", "{\"confirmation\":\"DELETE\"}", token), result -> {
            notifyUser("A játék véglegesen törölve.");
            openCatalog(); loadGames(currentPage);
        }, () -> updateCatalogActions());
    }

    private void toggleGameActive() {
        if (!"admin".equals(role)) return;
        Map<String, Object> game = selectedGame(); if (game == null) return;
        toggleGameActive(game);
    }

    private void toggleGameActive(Map<String, Object> game) {
        if (!"admin".equals(role)) return;
        boolean active = Boolean.TRUE.equals(game.get("is_active"));
        String reason = "";
        if (active) {
            String input = askText("JÁTÉK INAKTIVÁLÁSA", "Miért kerül ki a kölcsönzésből? (például sérült vagy elveszett lemez)");
            if (input == null) return;
            reason = input.trim();
            if (reason.isEmpty()) { notifyUser("Indoklás szükséges."); return; }
        } else if (!confirmAction("JÁTÉK AKTIVÁLÁSA", "Ismét elérhetővé tehető a játék?\n"+str(game.get("title")))) return;
        String body = "{\"is_active\":" + (!active) + ",\"reason\":" + (active ? jstr(reason) : "null") + "}";
        task("JÁTÉK ÁLLAPOTA...", () -> api.request("PATCH", "/admin/games/" + game.get("id") + "/active", body, token), o -> {
            notifyUser(active ? "A játék inaktiválva; az előzmények megmaradnak." : "A játék ismét aktív.");
            loadGames(currentPage);
            editGameById(game.get("id"));
        });
    }

    private static String valueOrBlank(Object value) { return value == null ? "" : value.toString(); }

    private static boolean validSteamUrl(String text) {
        String candidate = text.trim();
        if (candidate.isEmpty()) return true;
        if (candidate.length() > 2048) return false;
        try {
            URI url = URI.create(candidate);
            if (!"https".equalsIgnoreCase(url.getScheme()) || url.getUserInfo() != null) return false;
            String host = url.getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("store.steampowered.com") || host.equals("steamdb.info")
                    || host.equals("www.steamdb.info") || host.equals("help.steampowered.com");
        } catch (IllegalArgumentException exception) { return false; }
    }

    /** A gyorskeresés csak a már betöltött API-adatokban keres, nem módosítja az adatbázist. */
    private static String normalizedSearch(String input) {
        String text = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFD);
        return text.replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    /** Jól méretezhető keresősáv. Foglalásoknál szűrőfelugróval, az adatok API-hoz nem nyúlva. */
    private JPanel searchToolbar(JTable grid, DefaultTableModel model, int originalCount,
                                        String hint) {
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        grid.setRowSorter(sorter);
        JPanel toolbar = new JPanel(new BorderLayout(12, 0));
        toolbar.setOpaque(false);
        RoundedPanel inputPanel = new RoundedPanel(FIELD, new Color(43, 112, 108), 15);
        inputPanel.setLayout(new BorderLayout(9, 0));
        inputPanel.setBorder(new EmptyBorder(3, 10, 3, 7));
        JLabel glass = new JLabel(new MenuIcon("search"));
        inputPanel.add(glass, BorderLayout.WEST);
        JTextField query = input(20);
        query.setBorder(new EmptyBorder(5, 5, 5, 4));
        query.putClientProperty("placeholder", "Gyorskeresés... (játék, játékos...)");
        query.setToolTipText(hint + " – a gépelés azonnal szűr");
        query.setPreferredSize(new Dimension(150, 34));
        inputPanel.add(query, BorderLayout.CENTER);
        toolbar.add(inputPanel, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        buttons.setOpaque(false);
        JLabel resultCount = label(originalCount + " / " + originalCount + " találat", MUTED,
                new Font("Segoe UI", Font.PLAIN, 12));
        final String[] chosenStatus = {null};
        NeonButton find = new NeonButton("KERESÉS", true).compact();
        NeonButton filter = new NeonButton("SZŰRŐK", false).compact();
        NeonButton refresh = new NeonButton("FRISSÍTÉS", false).compact();
        find.setPreferredSize(new Dimension(119, 36));
        filter.setPreferredSize(new Dimension(117, 36));
        refresh.setPreferredSize(new Dimension(127, 36));
        Runnable apply = () -> {
            String needle = normalizedSearch(query.getText());
            String selection = chosenStatus[0];
            if (needle.isEmpty() && selection == null) sorter.setRowFilter(null);
            else sorter.setRowFilter(new RowFilter<DefaultTableModel, Integer>() {
                @Override public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                    int stateCol = model.findColumn("ÁLLAPOT");
                    if (selection != null && stateCol >= 0
                            && !selection.equalsIgnoreCase(String.valueOf(entry.getValue(stateCol)))) return false;
                    if (needle.isEmpty()) return true;
                    for (int i = 0; i < entry.getValueCount(); i++) {
                        Object value = entry.getValue(i);
                        if (value != null && normalizedSearch(String.valueOf(value)).contains(needle)) return true;
                    }
                    return false;
                }
            });
            resultCount.setText(grid.getRowCount() + " / " + originalCount + " találat");
        };
        javax.swing.Timer debounce = new javax.swing.Timer(220, e -> apply.run());
        debounce.setRepeats(false);
        query.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { debounce.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { debounce.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { debounce.restart(); }
        });
        query.addActionListener(e -> { debounce.stop(); apply.run(); });
        find.addActionListener(e -> { debounce.stop(); apply.run(); });
        refresh.addActionListener(e -> {
            if (hint.startsWith("A 'Függőben'")) showAdminReservations();
            else if (hint.startsWith("Keress játékcímre")) showAdminLoans();
            else { debounce.stop(); query.setText(""); sorter.setSortKeys(null); apply.run(); }
        });
        filter.addActionListener(e -> {
            JPopupMenu menu = new JPopupMenu();
            JMenuItem all = new JMenuItem("Összes rekord");
            all.addActionListener(x -> { chosenStatus[0] = null; query.setText(""); apply.run(); });
            menu.add(all);
            if (model.findColumn("ÁLLAPOT") >= 0) {
                for (String wanted : new String[]{"Függőben", "Átvéve", "Lemondva", "Lejárt"}) {
                    JMenuItem item = new JMenuItem(wanted);
                    item.addActionListener(x -> {
                        chosenStatus[0] = wanted;
                        query.setText("");
                        apply.run();
                    });
                    menu.add(item);
                }
            }
            menu.show(filter, 0, filter.getHeight());
        });
        buttons.add(resultCount); buttons.add(find); buttons.add(filter); buttons.add(refresh);
        toolbar.add(buttons, BorderLayout.EAST);
        toolbar.setBorder(new EmptyBorder(0, 0, 2, 0));
        return toolbar;
    }

    private void showActionRows(String title, String[] columns, List<Map<String,Object>> data, String[] keys,
                                String firstText, Consumer<Map<String,Object>> first,
                                String secondText, Consumer<Map<String,Object>> second) {
        boolean embedded = "admin".equals(role);
        JDialog d = embedded ? null : dialog(title, Math.min(1170, getWidth() - 40), 630);
        JPanel area = new JPanel(new BorderLayout(0, 13)); area.setOpaque(false);
        String subtitle = title.startsWith("JÁTÉKOS")
            ? "Név, e-mail vagy azonosító alapján kereshetsz. Válassz egy játékost a kezeléshez."
            : title.startsWith("FOGLALÁS")
                ? "A 'Függőben' állapotú foglalást adhatod át vagy mondhatod le."
                : "Keress játékcímre vagy játékosra. Visszahozást csak nyitott kölcsönzésre rögzíthetsz.";
        JPanel head = new JPanel(new BorderLayout(0, 12)); head.setOpaque(false);
        head.add(sectionHeader(title, data.size(), subtitle), BorderLayout.NORTH);
        String[] displayedColumns = Arrays.copyOf(columns, columns.length + 1);
        displayedColumns[columns.length] = " ";
        DefaultTableModel model = new DefaultTableModel(displayedColumns, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Map<String,Object> item : data) {
            Object[] values = new Object[keys.length+1];
            for (int i = 0; i < keys.length; i++) values[i] = friendlyTableValue(keys[i], item.get(keys[i]));
            values[keys.length] = "•••";
            model.addRow(values);
        }
        JTable grid = modernTable(model);
        for (int columnIndex = 0; columnIndex < keys.length; columnIndex++) {
            String key = keys[columnIndex];
            if ("player_name".equals(key))
                grid.getColumnModel().getColumn(columnIndex).setCellRenderer(new IllustratedCellRenderer("users"));
            else if ("reserved_at".equals(key) || "expires_at".equals(key)
                    || "borrowed_at".equals(key) || "returned_at".equals(key))
                grid.getColumnModel().getColumn(columnIndex).setCellRenderer(new IllustratedCellRenderer("calendar"));
        }
        int actionIndex = model.getColumnCount() - 1;
        grid.getColumnModel().getColumn(actionIndex).setMinWidth(45);
        grid.getColumnModel().getColumn(actionIndex).setMaxWidth(65);
        grid.getColumnModel().getColumn(actionIndex).setPreferredWidth(52);
        grid.getColumnModel().getColumn(actionIndex).setCellRenderer(new MoreActionsRenderer());
        grid.getColumnModel().getColumn(0).setMinWidth(48);
        grid.getColumnModel().getColumn(0).setMaxWidth(65);
        grid.getColumnModel().getColumn(0).setPreferredWidth(54);
        if (grid.getColumnCount() >= 6) {
            grid.getColumnModel().getColumn(1).setPreferredWidth(320);
            grid.getColumnModel().getColumn(2).setPreferredWidth(180);
            grid.getColumnModel().getColumn(3).setPreferredWidth(175);
            grid.getColumnModel().getColumn(4).setPreferredWidth(175);
            if (model.findColumn("ÁLLAPOT") >= 0) {
                javax.swing.table.TableColumn state = grid.getColumnModel().getColumn(model.findColumn("ÁLLAPOT"));
                state.setMinWidth(155);
                state.setPreferredWidth(160);
            }
        }
        grid.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (grid.columnAtPoint(e.getPoint()) != actionIndex) return;
                int viewRow = grid.rowAtPoint(e.getPoint());
                if (viewRow < 0) return;
                grid.setRowSelectionInterval(viewRow, viewRow);
                Map<String,Object> selectedRow = data.get(grid.convertRowIndexToModel(viewRow));
                JPopupMenu popup = new JPopupMenu();
                if (first != null) {
                    JMenuItem action = new JMenuItem(firstText);
                    action.addActionListener(event -> first.accept(selectedRow));
                    popup.add(action);
                }
                if (second != null) {
                    JMenuItem action = new JMenuItem(secondText);
                    action.addActionListener(event -> second.accept(selectedRow));
                    popup.add(action);
                }
                popup.show(grid, e.getX(), e.getY());
            }
        });
        head.add(searchToolbar(grid, model, data.size(), subtitle), BorderLayout.SOUTH);
        area.add(head, BorderLayout.NORTH);
        JScrollPane scroll = styledScroll(grid);
        area.add(tableCard(scroll), BorderLayout.CENTER);
        JPanel actions = actionCard();
        if (first != null) {
            NeonButton button = new NeonButton(firstText, true).compact();
            button.setPreferredSize(new Dimension(205, 39));
            button.addActionListener(e -> {
                int index = grid.getSelectedRow();
                if (index < 0) { notifyUser("Előbb jelölj ki egy sort a táblázatból."); return; }
                Map<String,Object> row = data.get(grid.convertRowIndexToModel(index));
                if (!embedded) d.dispose();
                first.accept(row);
            });
            actions.add(button);
        }
        if (second != null) {
            NeonButton button = new NeonButton(secondText, false).softDangerStyle().compact();
            button.setPreferredSize(new Dimension(222, 39));
            button.addActionListener(e -> {
                int index = grid.getSelectedRow();
                if (index < 0) { notifyUser("Előbb jelölj ki egy sort a táblázatból."); return; }
                Map<String,Object> row = data.get(grid.convertRowIndexToModel(index));
                if (!embedded) d.dispose();
                second.accept(row);
            });
            actions.add(button);
        }
        NeonButton close = new NeonButton("JÁTÉKARCHÍVUM", false).compact();
        close.setPreferredSize(new Dimension(175, 39));
        close.addActionListener(e -> { if (embedded) openCatalog(); else d.dispose(); });
        actions.add(close);
        area.add(actions, BorderLayout.SOUTH);
        if (embedded) {
            String key = title.startsWith("JÁTÉKOS") ? "users"
                    : title.startsWith("FOGLALÁS") ? "reservations" : "loans";
            showAdminView(key, area);
        } else { d.setContentPane(wrapDialog(d, area)); d.setVisible(true); }
    }


    /** Olvasható, görgethető megerősítés: a gombok sosem fedik a figyelmeztetést. */
    private boolean confirmAction(String title, String message) {
        final boolean[] accepted = {false};
        JDialog d = dialog(title, 620, 340);

        JPanel area = new JPanel(new BorderLayout(0, 14));
        area.setOpaque(false);
        area.add(label(title, GREEN, new Font("Segoe UI", Font.BOLD, 19)), BorderLayout.NORTH);

        JTextArea info = textArea(5);
        info.setText(message);
        info.setCaretPosition(0);
        info.setEditable(false);
        info.setFocusable(false);
        // A szöveg külön görgethető területet kap, nem nyomhatja le a gombokat.
        JScrollPane messageScroll = new JScrollPane(info,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        messageScroll.setBorder(BorderFactory.createLineBorder(LINE));
        messageScroll.getViewport().setBackground(FIELD);
        area.add(messageScroll, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        NeonButton yes = new NeonButton("✓  RENDBEN", true);
        yes.addActionListener(e -> { accepted[0] = true; d.dispose(); });
        NeonButton no = new NeonButton("MÉGSEM", false);
        no.addActionListener(e -> d.dispose());
        actions.add(no);
        actions.add(yes);
        area.add(actions, BorderLayout.SOUTH);

        d.setContentPane(wrapDialog(d, area));
        d.setVisible(true);
        return accepted[0];
    }

    /** Külön megerősítés a valódi adatbázis-törléshez. Az előzményeket a szerver védi.
     *  A figyelmeztetés görgethető, a DELETE mező és a gombok mindig láthatók. */
    private boolean confirmPermanentGameDeletion(Map<String, Object> game) {
        final boolean[] accepted = {false};
        JDialog window = dialog("VÉGLEGES TÖRLÉS", 680, 475);
        window.setMinimumSize(new Dimension(600, 420));

        JPanel body = new JPanel(new BorderLayout(0, 15));
        body.setOpaque(false);
        body.add(label("VÉGLEGES TÖRLÉS AZ ADATBÁZISBÓL", GREEN,
                new Font("Segoe UI", Font.BOLD, 19)), BorderLayout.NORTH);

        JTextArea info = textArea(6);
        info.setText("FIGYELEM: Ez a művelet véglegesen törli a játékot az adatbázisból!\n\n"
                + "Játék: " + str(game.get("title")) + "  (#" + str(game.get("id")) + ")\n\n"
                + "A törlés nem vonható vissza. Ha a játékhoz foglalási, kölcsönzési "
                + "vagy más előzmény tartozik, a szerver nem engedi a végleges törlést. "
                + "Ilyenkor használd az inaktiválást.");
        info.setCaretPosition(0);
        info.setEditable(false);
        info.setFocusable(false);
        // A figyelmeztetés az ablak közepén, önálló görgetési területen van.
        JScrollPane messageScroll = new JScrollPane(info,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        messageScroll.setBorder(BorderFactory.createLineBorder(LINE));
        messageScroll.getViewport().setBackground(FIELD);
        body.add(messageScroll, BorderLayout.CENTER);

        JPanel lower = new JPanel(new BorderLayout(0, 14));
        lower.setOpaque(false);
        JPanel prompt = new JPanel();
        prompt.setOpaque(false);
        prompt.setLayout(new BoxLayout(prompt, BoxLayout.Y_AXIS));
        JLabel instruction = label("A megerősítéshez írd be: DELETE", WHITE, BOLD);
        instruction.setAlignmentX(Component.LEFT_ALIGNMENT);
        prompt.add(instruction);
        prompt.add(Box.createVerticalStrut(9));
        JTextField confirmation = input(20);
        confirmation.setAlignmentX(Component.LEFT_ALIGNMENT);
        confirmation.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        confirmation.getAccessibleContext().setAccessibleName("Végleges törlés megerősítése: DELETE");
        prompt.add(confirmation);
        prompt.add(Box.createVerticalStrut(7));
        JLabel hint = label("A törlésgomb csak a pontos DELETE szóra aktiválódik.", MUTED,
                new Font("Segoe UI", Font.PLAIN, 12));
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        prompt.add(hint);
        lower.add(prompt, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        NeonButton cancel = new NeonButton("MÉGSEM", false);
        NeonButton confirm = new NeonButton("✓  VÉGLEGES TÖRLÉS", true).dangerStyle();
        confirm.setEnabled(false);
        cancel.addActionListener(e -> window.dispose());
        confirm.addActionListener(e -> {
            if (!"DELETE".equals(confirmation.getText().trim())) return;
            accepted[0] = true;
            window.dispose();
        });
        confirmation.addActionListener(e -> {
            if (confirm.isEnabled()) confirm.doClick();
        });
        confirmation.getDocument().addDocumentListener(new DocumentListener() {
            private void update() {
                boolean correct = "DELETE".equals(confirmation.getText().trim());
                confirm.setEnabled(correct);
                hint.setForeground(correct ? GREEN : MUTED);
                hint.setText(correct
                    ? "A megerősítés megfelelő. A törlés végleges!"
                    : "A törlésgomb csak a pontos DELETE szóra aktiválódik.");
            }
            @Override public void insertUpdate(DocumentEvent e) { update(); }
            @Override public void removeUpdate(DocumentEvent e) { update(); }
            @Override public void changedUpdate(DocumentEvent e) { update(); }
        });
        buttons.add(cancel);
        buttons.add(confirm);
        lower.add(buttons, BorderLayout.SOUTH);
        // BorderLayout választja el a görgethető szöveget az állandó gombsávtól.
        body.add(lower, BorderLayout.SOUTH);

        window.setContentPane(wrapDialog(window, body));
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent e) { confirmation.requestFocusInWindow(); }
        });
        window.setVisible(true);
        return accepted[0];
    }

    /** A belső üzenetekhez használt, biztonságos Markdown-alapú mini szerkesztő.
     * A kijelölt szöveg kiemelése a JTextPane-ben azonnal látszik; a szerver egyszerű
     * szöveges (Markdown) tartalmat kap, ezért az adatbázishoz nem kell hozzányúlni.
     */
    private String askRichMessage(String title, String recipient, String initial) {
        final String[] result = {null};
        JDialog d = dialog(title, 790, 580);
        JPanel root = new JPanel(new BorderLayout(0, 13)); root.setOpaque(false);
        JLabel who = label(recipient, MUTED, UI_FONT);
        root.add(who, BorderLayout.NORTH);
        JPanel editor = new JPanel(new BorderLayout(0, 8)); editor.setOpaque(false);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 2)); tools.setOpaque(false);
        JTextPane pane = new JTextPane();
        pane.setFont(new Font("Segoe UI", Font.PLAIN, 15));
        pane.setBackground(FIELD); pane.setForeground(WHITE); pane.setCaretColor(GREEN);
        pane.setSelectionColor(GREEN2); pane.setSelectedTextColor(WHITE);
        pane.setBorder(new EmptyBorder(15, 17, 15, 17));
        pane.setText(initial == null ? "" : initial);
        pane.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "retro-paragraph");
        pane.getActionMap().put("retro-paragraph", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { pane.replaceSelection("\n\n"); }
        });
        pane.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "retro-linebreak");
        pane.getActionMap().put("retro-linebreak", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { pane.replaceSelection("\n"); }
        });
        JButton bold = richButton("B", "Félkövér (Ctrl+B)");
        bold.setFont(new Font("Segoe UI", Font.BOLD, 16));
        bold.addActionListener(e -> toggleRichStyle(pane, "bold"));
        JButton italic = richButton("I", "Dőlt (Ctrl+I)");
        italic.setFont(new Font("Segoe UI", Font.ITALIC, 16));
        italic.addActionListener(e -> toggleRichStyle(pane, "italic"));
        JButton bullets = richButton("• LISTA", "Felsorolás kezdése a kurzornál");
        bullets.addActionListener(e -> { pane.replaceSelection("• "); pane.requestFocusInWindow(); });
        JButton undo = richButton("TÖRLÉS", "Teljes üzenet törlése");
        undo.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(d, "Törlöd az üzenet szövegét?", "Üzenet törlése",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) pane.setText("");
            pane.requestFocusInWindow();
        });
        tools.add(bold); tools.add(italic); tools.add(bullets); tools.add(undo);
        editor.add(tools, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(pane);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getViewport().setBackground(FIELD);
        editor.add(scroll, BorderLayout.CENTER);
        editor.add(label("Enter: új bekezdés  •  Shift+Enter: sortörés  •  Kijelölés után B vagy I: formázás", MUTED,
                new Font("Segoe UI", Font.PLAIN, 11)), BorderLayout.SOUTH);
        root.add(editor, BorderLayout.CENTER);
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); footer.setOpaque(false);
        NeonButton cancel = new NeonButton("MÉGSEM", false); cancel.addActionListener(e -> d.dispose());
        NeonButton ok = new NeonButton("✓  ÜZENET ÁTVÉTELE", true);
        ok.addActionListener(e -> {
            String message = richTextAsMarkdown(pane).trim();
            if (message.length() < 3 || message.length() > 2000) {
                JOptionPane.showMessageDialog(d, "Az üzenet 3–2000 karakter hosszú lehet.",
                        "Érvénytelen üzenet", JOptionPane.WARNING_MESSAGE);
                return;
            }
            result[0] = message; d.dispose();
        });
        footer.add(cancel); footer.add(ok); root.add(footer, BorderLayout.SOUTH);
        d.setContentPane(wrapDialog(d, root));
        SwingUtilities.invokeLater(pane::requestFocusInWindow);
        d.setVisible(true);
        return result[0];
    }

    private static JButton richButton(String caption, String tip) {
        JButton b = new JButton(withoutGlyph(caption));
        String buttonIcon = iconForText(caption);
        if (buttonIcon != null) { b.setIcon(new MenuIcon(buttonIcon)); b.setIconTextGap(5); }
        b.setFont(BOLD); b.setForeground(WHITE); b.setBackground(new Color(14, 53, 58));
        b.setFocusPainted(false); b.setToolTipText(tip);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
                new EmptyBorder(8, 13, 8, 13)));
        return b;
    }

    private static void toggleRichStyle(JTextPane pane, String kind) {
        AttributeSet current = pane.getCharacterAttributes();
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        if ("bold".equals(kind)) StyleConstants.setBold(attrs, !StyleConstants.isBold(current));
        else StyleConstants.setItalic(attrs, !StyleConstants.isItalic(current));
        pane.setCharacterAttributes(attrs, false);
        pane.requestFocusInWindow();
    }

    /** Visszafogott formátum: **félkövér**, *dőlt*, - felsorolás.
     * Sem JavaScript, sem ellenőrizetlen HTML nem kerül a szerverre.
     */
    private static String richTextAsMarkdown(JTextPane pane) {
        StyledDocument document = pane.getStyledDocument();
        StringBuilder out = new StringBuilder();
        boolean boldOpen = false, italicOpen = false;
        try {
            String raw = document.getText(0, document.getLength());
            boolean lineStart = true;
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (c == '\n') {
                    if (italicOpen) { out.append('*'); italicOpen = false; }
                    if (boldOpen) { out.append("**"); boldOpen = false; }
                    out.append('\n'); lineStart = true; continue;
                }
                if (lineStart && c == '•' && i + 1 < raw.length() && raw.charAt(i + 1) == ' ') {
                    out.append("- "); i++; lineStart = false; continue;
                }
                AttributeSet attrs = document.getCharacterElement(i).getAttributes();
                boolean b = StyleConstants.isBold(attrs);
                boolean it = StyleConstants.isItalic(attrs);
                if (italicOpen && !it) { out.append('*'); italicOpen = false; }
                if (boldOpen && !b) { out.append("**"); boldOpen = false; }
                if (b && !boldOpen) { out.append("**"); boldOpen = true; }
                if (it && !italicOpen) { out.append('*'); italicOpen = true; }
                if (c == '\\' || c == '*' || c == '_' || c == '`') out.append('\\');
                out.append(c); lineStart = false;
            }
            if (italicOpen) out.append('*');
            if (boldOpen) out.append("**");
        } catch (javax.swing.text.BadLocationException e) {
            return pane.getText();
        }
        return out.toString();
    }

    private String askText(String title,String question) {
        final String[] answer={null};JDialog d=dialog(title,580,330);
        JPanel area=new JPanel(new BorderLayout(0,15));area.setOpaque(false);
        area.add(label(question,MUTED,UI_FONT),BorderLayout.NORTH);
        JTextArea text=textArea(4);JScrollPane scroll=new JScrollPane(text);scroll.setBorder(BorderFactory.createLineBorder(LINE));
        area.add(scroll,BorderLayout.CENTER);
        JPanel buttons=new JPanel(new FlowLayout(FlowLayout.RIGHT));buttons.setOpaque(false);
        NeonButton cancel=new NeonButton("MÉGSEM",false);cancel.addActionListener(e->d.dispose());
        NeonButton ok=new NeonButton("✓  MEGERŐSÍTÉS",true);
        ok.addActionListener(e->{answer[0]=text.getText();d.dispose();});
        buttons.add(cancel);buttons.add(ok);area.add(buttons,BorderLayout.SOUTH);
        d.setContentPane(wrapDialog(d, area));d.setVisible(true);return answer[0];
    }

    private void arcadeNotice(String title,String message) {
        JDialog d=dialog(title,590,285);
        JPanel area=new JPanel(new BorderLayout(0,15));area.setOpaque(false);
        area.add(label(title,GREEN,new Font("Segoe UI",Font.BOLD,20)),BorderLayout.NORTH);
        JTextArea info=textArea(4);info.setOpaque(false);info.setText(message);info.setEditable(false);
        area.add(info,BorderLayout.CENTER);
        NeonButton close=new NeonButton("BEZÁRÁS",true);close.addActionListener(e->d.dispose());
        JPanel footer=new JPanel(new FlowLayout(FlowLayout.RIGHT));footer.setOpaque(false);footer.add(close);
        area.add(footer,BorderLayout.SOUTH);d.setContentPane(wrapDialog(d, area));d.setVisible(true);
    }

    /** Egységes, kétoszlopos űrlap: rögzített gombsor és olvasható, lekerekített mezők. */
    private void showNewGame() {
        if (!"admin".equals(role)) { notifyUser("Új játékot csak az adminisztrátor vehet fel."); return; }
        JPanel area = new JPanel(new BorderLayout(0, 15)); area.setOpaque(false);
        JPanel heading = new JPanel(); heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel titleLabel = label("ÚJ JÁTÉK FELVÉTELE", GREEN, new Font("Segoe UI", Font.BOLD, 23));
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT); heading.add(titleLabel);
        heading.add(Box.createVerticalStrut(6));
        JLabel subtitle = label("Töltsd ki a játék adatait. A mentés után a rekord a játékkatalógusban jelenik meg.", MUTED, UI_FONT);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT); heading.add(subtitle);
        area.add(heading, BorderLayout.NORTH);

        JTextField title = input(28), genre = input(28), platform = input(28);
        JTextField year = input(28), publisher = input(28), steamUrl = input(36);
        JTextArea description = textArea(4), requirements = textArea(4);
        steamUrl.setToolTipText("Steam Store vagy SteamDB HTTPS-hivatkozás. Üresen is hagyható.");

        JPanel left = formBody(), right = formBody();
        fieldRow(left, "JÁTÉK CÍME *", title);
        fieldRow(left, "MŰFAJ", genre);
        fieldRow(left, "KIADÓ", publisher);
        fieldRow(right, "PLATFORM", platform);
        fieldRow(right, "MEGJELENÉS ÉVE", year);
        fieldRow(right, "STEAM / STEAMDB LINK (HTTPS)", steamUrl);
        JPanel basicGrid = new JPanel(new GridLayout(1, 2, 18, 0)); basicGrid.setOpaque(false);
        basicGrid.add(left); basicGrid.add(right);
        RoundedPanel basicCard = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        basicCard.setLayout(new BorderLayout(0, 13));
        basicCard.setBorder(new EmptyBorder(16, 19, 7, 19));
        basicCard.add(label("ALAPADATOK", GREEN, BOLD), BorderLayout.NORTH);
        basicCard.add(basicGrid, BorderLayout.CENTER);

        JPanel textLeft = formBody(), textRight = formBody();
        fieldRow(textLeft, "JÁTÉK LEÍRÁSA", styledScroll(description));
        fieldRow(textRight, "MINIMUM GÉPIGÉNY", styledScroll(requirements));
        JPanel longGrid = new JPanel(new GridLayout(1, 2, 18, 0)); longGrid.setOpaque(false);
        longGrid.add(textLeft); longGrid.add(textRight);
        RoundedPanel longCard = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        longCard.setLayout(new BorderLayout(0, 11));
        longCard.setBorder(new EmptyBorder(16, 19, 4, 19));
        longCard.add(label("LEÍRÁS ÉS GÉPIGÉNY", GREEN, BOLD), BorderLayout.NORTH);
        longCard.add(longGrid, BorderLayout.CENTER);

        JPanel stacked = new JPanel(); stacked.setOpaque(false);
        stacked.setLayout(new BoxLayout(stacked, BoxLayout.Y_AXIS));
        basicCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        basicCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 300));
        stacked.add(basicCard);
        stacked.add(Box.createVerticalStrut(13));
        longCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        longCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 220));
        stacked.add(longCard);
        stacked.add(Box.createVerticalGlue());
        JScrollPane scroll = styledScroll(stacked);
        scroll.setOpaque(false); scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setValue(0);
        area.add(scroll, BorderLayout.CENTER);

        NeonButton save = new NeonButton("＋  JÁTÉK MENTÉSE", true);
        save.addActionListener(e -> {
            if (title.getText().trim().isEmpty()) { notifyUser("A játék címe kötelező."); return; }
            if (!year.getText().trim().isEmpty()) {
                try {
                    int n = Integer.parseInt(year.getText().trim());
                    if (n < 1970 || n > 2100) throw new NumberFormatException();
                } catch (NumberFormatException ex) { notifyUser("Az év 1970 és 2100 közötti szám lehet."); return; }
            }
            if (!validSteamUrl(steamUrl.getText())) {
                notifyUser("A Steam-link HTTPS-cím legyen a store.steampowered.com vagy steamdb.info oldalról."); return;
            }
            String body = "{\"title\":" + jstr(title.getText())
                + ",\"genre\":" + jnullable(genre.getText())
                + ",\"platform\":" + jnullable(platform.getText())
                + ",\"release_year\":" + (year.getText().trim().isEmpty() ? "null" : year.getText().trim())
                + ",\"publisher\":" + jnullable(publisher.getText())
                + ",\"description\":" + jnullable(description.getText())
                + ",\"minimum_requirements\":" + jnullable(requirements.getText())
                + ",\"steam_url\":" + jnullable(steamUrl.getText()) + "}";
            save.setEnabled(false);
            task("ÚJ JÁTÉK MENTÉSE...", () -> api.request("POST", "/admin/games", body, token), response -> {
                Map<String, Object> record = map(map(response).get("data"));
                openCatalog();
                status.setText("✓ Új játék hozzáadva: " + str(record.get("title")));
                notifyUser("Játék sikeresen felvéve!\nID: " + record.get("id") + "\nCím: " + record.get("title"));
                search.setText(str(record.get("title")));
                loadGames(1);
            }, () -> save.setEnabled(true));
        });
        NeonButton cancel = new NeonButton("VISSZA A JÁTÉKOKHOZ", false);
        cancel.addActionListener(e -> openCatalog());
        RoundedPanel actionBar = new RoundedPanel(new Color(9, 31, 38), LINE, 18);
        actionBar.setLayout(new BorderLayout(12, 0));
        actionBar.setBorder(new EmptyBorder(9, 16, 9, 13));
        actionBar.add(label("* A játék címe kötelező. A többi adat később módosítható.", MUTED,
                new Font("Segoe UI", Font.PLAIN, 12)), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0)); buttons.setOpaque(false);
        buttons.add(cancel); buttons.add(save);
        actionBar.add(buttons, BorderLayout.EAST);
        area.add(actionBar, BorderLayout.SOUTH);
        showAdminView("new", area);
    }

    /** Témakörökre bontott, kattintható útmutató, a tényleges kezelőfelülethez igazítva. */
    private void showHelp() {
        final String[] topicNames = {
            "Első lépések", "Játékarchívum", "Új játék felvétele", "Foglalások",
            "Kölcsönzések", "Játékosok", "Üzenetek", "Weboldal és rendszer", "Hibaelhárítás"
        };
        final String[] topicIcons = {
            "help", "games", "plus", "calendar", "loan", "users", "mail", "settings", "help"
        };
        JPanel page = new JPanel(new BorderLayout(0, 16));
        page.setOpaque(false);
        JPanel header = new JPanel(new BorderLayout(0, 5));
        header.setOpaque(false);
        header.add(label("RETRO CONTROL  /  PROGRAM HASZNÁLATA", GREEN,
                new Font("Segoe UI", Font.BOLD, 22)), BorderLayout.NORTH);
        header.add(label("Keresd ki a témát bal oldalon. A lépéseket a program menüpontjai szerint írtam le.",
                MUTED, new Font("Segoe UI", Font.PLAIN, 13)), BorderLayout.SOUTH);
        page.add(header, BorderLayout.NORTH);

        JPanel split = new JPanel(new BorderLayout(14, 0));
        split.setOpaque(false);
        RoundedPanel navigation = new RoundedPanel(new Color(10, 33, 42), LINE, 22);
        navigation.setLayout(new BorderLayout());
        navigation.setPreferredSize(new Dimension(266, 250));
        navigation.setBorder(new EmptyBorder(15, 11, 12, 11));
        JLabel menuTitle = label("TÉMAKÖRÖK", new Color(144, 187, 208),
                new Font("Segoe UI", Font.BOLD, 11));
        menuTitle.setBorder(new EmptyBorder(0, 8, 11, 0));
        navigation.add(menuTitle, BorderLayout.NORTH);
        JPanel topicMenu = new JPanel();
        topicMenu.setOpaque(false);
        topicMenu.setLayout(new BoxLayout(topicMenu, BoxLayout.Y_AXIS));
        NavButton[] topicButtons = new NavButton[topicNames.length];
        JPanel topicsView = new JPanel(new CardLayout());
        topicsView.setOpaque(false);
        for (int i = 0; i < topicNames.length; i++) {
            final int choice = i;
            NavButton button = new NavButton(topicNames[i], topicIcons[i], false);
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43));
            button.setPreferredSize(new Dimension(243, 43));
            button.addActionListener(e -> {
                for (int j = 0; j < topicButtons.length; j++) {
                    if (topicButtons[j] != null) topicButtons[j].setSelected(j == choice);
                }
                ((CardLayout) topicsView.getLayout()).show(topicsView, "topic-" + choice);
                JPanel selectedTopic = (JPanel) topicsView.getComponent(choice);
                JScrollPane selectedScroll = (JScrollPane) selectedTopic.getClientProperty("helpScroll");
                SwingUtilities.invokeLater(() -> selectedScroll.getVerticalScrollBar().setValue(0));
            });
            topicButtons[i] = button;
            topicMenu.add(button);
            topicMenu.add(Box.createVerticalStrut(6));
            topicsView.add(helpTopicPanel(i), "topic-" + i);
        }
        topicButtons[0].setSelected(true);
        JScrollPane menuScroll = styledScroll(topicMenu);
        menuScroll.setBorder(null);
        menuScroll.setOpaque(false);
        menuScroll.getViewport().setOpaque(false);
        navigation.add(menuScroll, BorderLayout.CENTER);
        split.add(navigation, BorderLayout.WEST);
        split.add(topicsView, BorderLayout.CENTER);
        page.add(split, BorderLayout.CENTER);
        SwingUtilities.invokeLater(() -> {
            JPanel firstTopic = (JPanel) topicsView.getComponent(0);
            JScrollPane firstScroll = (JScrollPane) firstTopic.getClientProperty("helpScroll");
            firstScroll.getVerticalScrollBar().setValue(0);
        });
        if ("admin".equals(role)) showAdminView("help", page);
        else {
            JDialog dialog = dialog("RETRO CONTROL  /  ÚTMUTATÓ", 1010, 700);
            dialog.setContentPane(wrapDialog(dialog, page));
            dialog.setVisible(true);
        }
    }

    /** Egy kiválasztott súgótéma önálló, görgethető tartalma. */
    private JPanel helpTopicPanel(int topic) {
        String title;
        String subtitle;
        String[][] steps;
        String tip;
        switch (topic) {
            case 0 -> {
                title = "ELSŐ LÉPÉSEK";
                subtitle = "Így indítsd el a webes és az asztali részt együtt.";
                steps = new String[][]{
                    {"Indítsd el a hátteret", "A játékok, foglalások és üzenetek az adatbázisban vannak. Indítsd el a MySQL-t és a Laravel szervert. A helyi API alapértelmezett címe: http://127.0.0.1:8001/api."},
                    {"Nézd meg a szerverkapcsolatot", "Nyisd meg a Szerver beállítása / Szerverkapcsolat menüt. Ha máshol fut a Laravel, itt adhatod meg a helyes API-címet és ellenőrizheted a kapcsolatot."},
                    {"Lépj be a megfelelő fiókkal", "A vendég a játékokat böngészheti. Admin belépéssel a foglalások, kölcsönzések, játékosok és üzenetek kezelése is elérhető."}
                };
                tip = "Az asztali telepítő a Laravel szervert és a MySQL-adatbázist nem telepíti fel.";
            }
            case 1 -> {
                title = "JÁTÉKARCHÍVUM";
                subtitle = "Játékok keresése, megtekintése és kezelése.";
                steps = new String[][]{
                    {"Keresés és szűrés", "A Gyorskeresőbe írd be a játék címét. Admin módban külön szűrhetsz műfajra, platformra, kiadóra, évre és állapotra is."},
                    {"Rendezés és lapozás", "Az oszlopfejlécen kattintva módosíthatod a rendezést. A szűrés és a rendezés a teljes játékadatbázisra vonatkozik; az oldalváltás a találatok között léptet."},
                    {"Játék módosítása", "Jelölj ki egy játékot a listában, majd válaszd a Szerkesztés gombot. Az inaktiválás nem törli a játékot; a végleges törlést csak indokolt esetben használd."}
                };
                tip = "Ha egy játék hiányzik a listából, először töröld a szűrőket, majd frissítsd a katalógust.";
            }
            case 2 -> {
                title = "ÚJ JÁTÉK FELVÉTELE";
                subtitle = "Új rekord hozzáadása az archívumhoz.";
                steps = new String[][]{
                    {"Nyisd meg az Új játék menüt", "Admin módban az Új játék gombbal nyithatod meg az adatlapot. A kötelező mezőket töltsd ki, mielőtt mentenél."},
                    {"Ellenőrizd a játék adatait", "Nézd át a címet, műfajt, platformot, kiadót, megjelenési évet és a további leírásokat. Egy rossz adat később a weboldalon is megjelenhet."},
                    {"Mentsd el, majd keresd vissza", "A mentés után a játék bekerül a Laravel adatbázisába. Ellenőrizd a játékarchívumban, hogy megjelent-e."}
                };
                tip = "Játékot szerkeszteni vagy felvenni csak adminisztrátori jogosultsággal lehet.";
            }
            case 3 -> {
                title = "FOGLALÁSOK ÉS ÁTVÉTEL";
                subtitle = "A weboldalon leadott foglalások feldolgozása.";
                steps = new String[][]{
                    {"Új foglalás érkezik", "A játékos a weboldalon foglal. A Retro Control admin módban ellenőrzi az új foglalásokat, és jelzést adhat a menügombon vagy felugró értesítéssel."},
                    {"Válaszd ki a függőben lévő rekordot", "Nyisd meg a Foglalások / átvétel menüt, keresd meg a foglalást, majd jelöld ki a megfelelő sort."},
                    {"Átvétel vagy lemondás", "Az Átvétel rögzítése aktív kölcsönzést hoz létre. Ha a foglalást nem teljesítitek, a Foglalás lemondása műveletet használd. Lemondott foglalás nem adható át."}
                };
                tip = "Az értesítés nem helyettesíti a foglalás ellenőrzését. Mindig nézd meg a rekord állapotát.";
            }
            case 4 -> {
                title = "KÖLCSÖNZÉSEK";
                subtitle = "A kiadott játékok és visszahozások nyilvántartása.";
                steps = new String[][]{
                    {"Nyisd meg a Kölcsönzések menüt", "Itt láthatod azokat a játékokat, amelyeket már átvettek. A keresés segít játékcím, játékos vagy azonosító alapján."},
                    {"Válaszd ki a megfelelő kölcsönzést", "A táblázatban kattints az adott sorra. A visszahozást csak nyitott kölcsönzésnél lehet rögzíteni."},
                    {"Rögzítsd a visszahozást", "A Visszahozás rögzítése gombbal lezárhatod a kölcsönzést. Ezután frissítsd a listát, és ellenőrizd a játék állapotát."}
                };
                tip = "A foglalás és a kölcsönzés nem ugyanaz: a kölcsönzés az átvétel rögzítése után kezdődik.";
            }
            case 5 -> {
                title = "JÁTÉKOSOK KEZELÉSE";
                subtitle = "Játékoskártyák, fiókállapot és üzenetküldés.";
                steps = new String[][]{
                    {"Keresd meg a játékost", "A Játékosok menüben név, e-mail-cím vagy azonosító alapján kereshetsz. Minden játékos külön kártyán jelenik meg."},
                    {"Nyisd meg a Kezelés ablakot", "A kártyán a Kezelés gombbal megnyílik a játékos adatlapja. Itt üzenetet küldhetsz, megnézheted az üzenetelőzményeket vagy módosíthatod a tiltást."},
                    {"Fiók letiltása vagy törlése", "A letiltás később feloldható. A fiók végleges törlése visszafordíthatatlan; kölcsönzési előzmény esetén a szerver megtilthatja."}
                };
                tip = "Ha csak átmenetileg kell korlátozni valakit, a törlés helyett a letiltás a megfelelő választás.";
            }
            case 6 -> {
                title = "ÜZENETEK ÉS VÁLASZOK";
                subtitle = "A weboldalról érkező üzenetek kezelése.";
                steps = new String[][]{
                    {"Válassz beszélgetést", "Az Üzenetek menüben a bal oldali listából válassz egy játékosi üzenetet. Az olvasatlan üzeneteket külön jelölés mutatja."},
                    {"Olvasd el, majd válaszolj", "A kiválasztott üzenet tartalma a jobb oldalon jelenik meg. A válaszmezőben írj választ, vagy használd a formázott üzenetírást a tagoláshoz."},
                    {"Archiválás és visszakeresés", "Az Archiválás eltávolítja a levelet az aktív listából, de nem törli végleg. Az Archivált üzenetek nézettel ismét megtalálható."}
                };
                tip = "Az üzenet a játékos webes profiljába érkezik, nem e-mailként.";
            }
            case 7 -> {
                title = "WEBOLDAL ÉS RENDSZER";
                subtitle = "Kapcsolat, időzóna, nyilvánosság és munkamenet.";
                steps = new String[][]{
                    {"Weboldal állapota", "Admin módban a Weboldal állapota menüben kezelhető, hogy a nyilvános foglalás engedélyezett-e. Ez nem állítja le magát a Laravel szervert."},
                    {"Szerver és időzóna", "A Szerver beállítása menüben az API-kapcsolatot ellenőrizheted. Az Időzóna kiválasztása csak az órát és a dátumok megjelenítését változtatja meg."},
                    {"Kijelentkezés és kilépés", "A Kijelentkezés bezárja az aktuális felhasználói munkamenetet, de a programot nem. A Kilépés az alkalmazást zárja be, külön megerősítés után."}
                };
                tip = "Ha az API-címet módosítanád, előbb jelentkezz ki az aktuális fiókból.";
            }
            default -> {
                title = "HIBAELHÁRÍTÁS";
                subtitle = "A leggyakoribb gondok és az első ellenőrzések.";
                steps = new String[][]{
                    {"Nem jelennek meg a játékok", "Nézd meg, fut-e a MySQL és a Laravel szerver. A Szerverkapcsolat menüben teszteld az API-t; alaphelyzetben a http://127.0.0.1:8001/api címet használjuk."},
                    {"Nem látod az admin menüpontokat", "Ellenőrizd, hogy valóban adminisztrátori fiókkal léptél-e be. Vendég módban az adminisztrációs műveletek nem érhetők el."},
                    {"Késik az értesítés", "A Retro Control rendszeres időközönként kérdezi le az új foglalásokat és üzeneteket. A hálózati válaszidő befolyásolhatja, mikor jelenik meg a jelzés."},
                    {"A szerver elutasít egy műveletet", "Olvasd el a hibaüzenetet. Lehet hiányzó jogosultság, hibás állapot vagy olyan rekord, amelyet az előzményei miatt nem lehet törölni."}
                };
                tip = "Ha hibát keresel, először a Szerverkapcsolatot teszteld, majd nézd meg a művelet pontos hibaüzenetét.";
            }
        }
        JPanel article = new JPanel(new BorderLayout(0, 12));
        article.setOpaque(false);
        JPanel headline = new JPanel();
        headline.setOpaque(false);
        headline.setLayout(new BoxLayout(headline, BoxLayout.Y_AXIS));
        JLabel titleLabel = label(title, WHITE, new Font("Segoe UI", Font.BOLD, 20));
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        headline.add(titleLabel);
        headline.add(Box.createVerticalStrut(7));
        JLabel subtitleLabel = label(subtitle, MUTED, new Font("Segoe UI", Font.PLAIN, 13));
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        headline.add(subtitleLabel);
        article.add(headline, BorderLayout.NORTH);

        StretchCardList stepsList = new StretchCardList();
        stepsList.setBorder(new EmptyBorder(1, 1, 5, 8));
        for (int i = 0; i < steps.length; i++) {
            addHelpStep(stepsList, i + 1, steps[i][0], steps[i][1]);
        }
        RoundedPanel note = new RoundedPanel(new Color(34, 45, 50),
                new Color(99, 98, 70), 19);
        note.setLayout(new BorderLayout(10, 0));
        note.setBorder(new EmptyBorder(14, 16, 15, 16));
        JLabel tipTitle = label("TIPP", GOLD, new Font("Segoe UI", Font.BOLD, 12));
        note.add(tipTitle, BorderLayout.NORTH);
        JTextArea tipBody = helpBody(tip);
        note.add(tipBody, BorderLayout.CENTER);
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        note.setMaximumSize(new Dimension(Integer.MAX_VALUE, 95));
        note.setPreferredSize(new Dimension(540, 95));
        stepsList.add(note);
        stepsList.add(Box.createVerticalStrut(12));
        JScrollPane scroll = styledScroll(stepsList);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(CARD);
        article.add(scroll, BorderLayout.CENTER);
        article.putClientProperty("helpScroll", scroll);
        return article;
    }

    private static JTextArea helpBody(String text) {
        JTextArea body = new JTextArea(text);
        body.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        body.setForeground(WHITE);
        body.setOpaque(false);
        body.setEditable(false);
        body.setFocusable(false);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        body.setMargin(new Insets(0, 0, 0, 0));
        body.setBorder(null);
        return body;
    }

    private static void addHelpStep(JPanel list, int number, String title, String detail) {
        RoundedPanel card = new RoundedPanel(new Color(12, 40, 47), LINE, 20);
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        card.setLayout(new BorderLayout(13, 0));
        JLabel index = label(String.format(Locale.ROOT, "%02d", number), GREEN,
                new Font("Consolas", Font.BOLD, 20));
        index.setVerticalAlignment(SwingConstants.TOP);
        index.setPreferredSize(new Dimension(40, 34));
        card.add(index, BorderLayout.WEST);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setOpaque(false);
        content.add(label(title, WHITE, new Font("Segoe UI", Font.BOLD, 15)), BorderLayout.NORTH);
        content.add(helpBody(detail), BorderLayout.CENTER);
        card.add(content, BorderLayout.CENTER);
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 125));
        card.setPreferredSize(new Dimension(540, 125));
        list.add(card);
        list.add(Box.createVerticalStrut(11));
    }

    /** A jóváhagyott látványtervhez igazított, valódi Swing-vezérlőkből felépített Névjegy. */
    private void showAbout() {
        final int width = 856, height = 638;
        JDialog d = dialog("RETRO CONTROL  /  NÉVJEGY", width, height);
        d.setResizable(false);
        JPanel surface = new JPanel(null) {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0,0,new Color(4,36,37),0,getHeight(),BG));
                g.fillRect(0,0,getWidth(),getHeight());
                g.setColor(new Color(30,184,147));
                g.setStroke(new BasicStroke(1.1f));
                g.drawRoundRect(1,1,getWidth()-3,getHeight()-3,19,19);
                g.dispose();
            }
        };
        surface.setBackground(BG);
        surface.setOpaque(true);
        // Header: app icon, section title, and native close control.
        JLabel logo = new JLabel();
        if (brandIcon != null) logo.setIcon(new ImageIcon(brandIcon.getScaledInstance(35,35,Image.SCALE_SMOOTH)));
        logo.setBounds(28,9,38,38); surface.add(logo);
        aboutLabel(surface,"RETRO CONTROL / NÉVJEGY",GREEN,20,Font.BOLD,77,8,610,43);
        NeonButton closeTop = new NeonButton("×",false);
        closeTop.setBounds(width-70,9,48,38);
        closeTop.addActionListener(e->d.dispose());
        surface.add(closeTop);

        // The illustration is image-only. Both title and version badge are sharp Swing text.
        AboutHero artwork = new AboutHero();
        artwork.setBounds(20,54,width-40,121);
        artwork.setLayout(null);
        aboutLabel(artwork,"RETRO JÁTÉK KÖLCSÖNZŐ",GREEN,30,Font.BOLD,31,10,530,48);
        RoundedPanel version = new RoundedPanel(new Color(25,41,38),new Color(230,172,49),16);
        version.setLayout(new BorderLayout());version.setBounds(30,63,295,41);
        JLabel versionText = label("Retro Control – verzió "+APP_VERSION, GOLD,new Font("Segoe UI",Font.BOLD,17));
        versionText.setHorizontalAlignment(SwingConstants.CENTER);
        version.add(versionText);artwork.add(version);
        surface.add(artwork);

        RoundedPanel author = new RoundedPanel(new Color(7,53,53),new Color(30,168,139),20);
        author.setLayout(null);author.setBounds(20,186,width-40,69);
        JLabel person = new JLabel(new MenuIcon("users"));
        person.setHorizontalAlignment(SwingConstants.CENTER);
        person.setBounds(18,12,43,43);
        person.setBorder(BorderFactory.createLineBorder(new Color(30,166,135)));
        author.add(person);
        JSeparator authorSep = new JSeparator(SwingConstants.VERTICAL);
        authorSep.setForeground(new Color(53,200,163));
        authorSep.setBounds(80,13,2,43);author.add(authorSep);
        aboutLabel(author,"Készítette:",MUTED,15,Font.PLAIN,109,6,290,24);
        aboutLabel(author,"Farkas Tamás",WHITE,22,Font.BOLD,109,28,400,34);
        surface.add(author);

        // Reference-sized two-column content, without the previous huge gaps.
        int columnY=266, columnH=253;
        RoundedPanel tech = new RoundedPanel(new Color(7,34,41),new Color(21,167,137),20);
        tech.setLayout(null);tech.setBounds(20,columnY,466,columnH);
        JLabel techIcon = new JLabel(new MenuIcon("laravel"));techIcon.setBounds(20,14,30,28);tech.add(techIcon);
        aboutLabel(tech,"TECHNOLÓGIÁK",GREEN,19,Font.BOLD,55,9,370,38);
        aboutTechRowExact(tech,0,"java","Asztali kliens","Java 17+ / Swing");
        aboutTechRowExact(tech,1,"laravel","Backend","PHP / Laravel REST API");
        aboutTechRowExact(tech,2,"mysql","Adatbázis","MySQL");
        aboutTechRowExact(tech,3,"shield","Hitelesítés","Laravel Sanctum");
        aboutTechRowExact(tech,4,"globe","Kommunikáció","HTTP(S) / JSON");
        surface.add(tech);

        AboutProjectPanel project = new AboutProjectPanel();
        project.setLayout(null);project.setBounds(499,columnY,width-519,columnH);
        JLabel projectIcon = new JLabel(new MenuIcon("games"));
        projectIcon.setBounds(18,13,30,28);project.add(projectIcon);
        aboutLabel(project,"PROJEKTLEÍRÁS",GREEN,18,Font.BOLD,50,9,277,39);
        JSeparator titleLine = new JSeparator(SwingConstants.HORIZONTAL);
        titleLine.setForeground(new Color(60,182,155));
        titleLine.setBounds(22,50,project.getBounds().width-45,2);project.add(titleLine);
        aboutLabel(project,"Szoftverfejlesztő és -tesztelő",GOLD,16,Font.BOLD,22,66,300,28);
        aboutLabel(project,"vizsgaremek.",GOLD,16,Font.BOLD,22,93,260,28);
        surface.add(project);

        RoundedPanel footer = new RoundedPanel(new Color(7,38,43),new Color(24,166,137),20);
        footer.setLayout(null);footer.setBounds(20,531,width-40,86);
        NeonButton close = new NeonButton("BEZÁRÁS",true);
        close.setFont(new Font("Segoe UI",Font.BOLD,18));
        close.setBounds(footer.getBounds().width-174,16,154,50);
        close.addActionListener(e->d.dispose());
        footer.add(close);surface.add(footer);

        d.setContentPane(surface);
        showDimmedDialog(d);
    }

    private static void aboutLabel(JPanel parent, String value, Color color, int size,
                                   int style, int x, int y, int width, int height) {
        JLabel text = label(value,color,new Font("Segoe UI",style,size));
        text.setBounds(x,y,width,height);
        parent.add(text);
    }

    private static void aboutTechRowExact(JPanel tech,int i,String glyph,String heading,String value) {
        RoundedPanel row = new RoundedPanel(new Color(10,48,51),new Color(26,104,96),13);
        row.setLayout(null);row.setBounds(18,50+i*38,430,34);
        RoundedPanel iconBackground=new RoundedPanel(new Color(13,100,81),new Color(33,179,128),12);
        iconBackground.setLayout(new BorderLayout());iconBackground.setBounds(1,1,44,31);
        JLabel icon=new JLabel(new MenuIcon(glyph));
        icon.setHorizontalAlignment(SwingConstants.CENTER);
        iconBackground.add(icon);row.add(iconBackground);
        aboutLabel(row,heading+":",WHITE,12,Font.BOLD,53,2,119,30);
        JSeparator separator=new JSeparator(SwingConstants.VERTICAL);
        separator.setForeground(new Color(53,139,130));separator.setBounds(190,7,2,19);row.add(separator);
        aboutLabel(row,value,MUTED,13,Font.PLAIN,201,2,220,30);
        tech.add(row);
    }

    private static class AboutHero extends RoundedPanel {
        private Image background;
        AboutHero() {
            super(new Color(7,34,41),new Color(25,165,144),20);
            try (java.io.InputStream in=RetroClient.class.getResourceAsStream("/assets/about-clean-banner.png")) {
                if (in!=null)background=ImageIO.read(in);
            } catch(IOException ignored) { }
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (background==null)return;
            Graphics2D g=(Graphics2D)graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setClip(new RoundRectangle2D.Double(2,2,getWidth()-4,getHeight()-5,20,20));
            g.drawImage(background,2,2,getWidth()-4,getHeight()-5,null);
            g.dispose();
        }
    }
    private static class AboutProjectPanel extends RoundedPanel {
        AboutProjectPanel(){super(new Color(7,34,41),new Color(21,167,137),20);}
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g=(Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(23,136,107,55));
            g.setStroke(new BasicStroke(6,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            int x=getWidth()-158,y=getHeight()-112;
            g.drawRoundRect(x,y,185,115,43,43);
            g.setStroke(new BasicStroke(5,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.drawLine(x+39,y+40,x+39,y+74);g.drawLine(x+22,y+57,x+56,y+57);
            g.fillOval(x+136,y+41,13,13);g.fillOval(x+155,y+62,13,13);
            g.dispose();
        }
    }

    private void showRows(String title, String[] columns, List<Map<String, Object>> data, String[] keys) {
        JDialog d = dialog(title, Math.min(1120, getWidth()-80), 550);
        JPanel area = new JPanel(new BorderLayout(0, 16)); area.setOpaque(false);
        area.add(sectionHeader(title, data.size(), "Áttekintés a nyilvántartás aktuális adataiból."), BorderLayout.NORTH);
        DefaultTableModel mod = new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Map<String, Object> row : data) {
            Object[] values = new Object[keys.length];
            for (int i = 0; i < keys.length; i++) {
                Object value = row.get(keys[i]);
                values[i] = friendlyTableValue(keys[i], value);
            }
            mod.addRow(values);
        }
        JTable list = modernTable(mod);
        list.setAutoCreateRowSorter(true);
        JScrollPane scroll = styledScroll(list);
        area.add(tableCard(scroll), BorderLayout.CENTER);
        NeonButton close = new NeonButton("BEZÁRÁS", false);
        close.addActionListener(e -> d.dispose());
        JPanel bottom = actionCard();
        bottom.add(close); area.add(bottom, BorderLayout.SOUTH);
        d.setContentPane(wrapDialog(d, area));
        d.setVisible(true);
    }

    private void showText(String title, String text) {
        JDialog d = dialog(title, 670, 520);
        JPanel area = new JPanel(new BorderLayout(0, 12)); area.setOpaque(false);
        area.add(label(title, GREEN, new Font("Segoe UI", Font.BOLD, 22)), BorderLayout.NORTH);
        JTextArea t = textArea(18); t.setText(text); t.setEditable(false); t.setCaretPosition(0);
        JScrollPane scroll = styledScroll(t);
        RoundedPanel textCard = new RoundedPanel(new Color(9, 31, 38), LINE, 20);
        textCard.setLayout(new BorderLayout()); textCard.setBorder(new EmptyBorder(10, 12, 10, 12));
        textCard.add(scroll, BorderLayout.CENTER);
        area.add(textCard, BorderLayout.CENTER);
        NeonButton close = new NeonButton("BEZÁRÁS", false);
        close.addActionListener(e -> d.dispose());
        JPanel bottom = actionCard(); bottom.add(close);
        area.add(bottom, BorderLayout.SOUTH);
        d.setContentPane(wrapDialog(d, area)); d.setVisible(true);
    }

    private void task(String doing, Callable<Object> work, Consumer<Object> done) {
        task(doing, work, done, () -> {});
    }
    /** Háttérben futó, 5 másodpercenkénti admin értesítés-ellenőrzés.
     * Csak a már létező REST végpontokat használja; új tábla vagy migráció nem kell.
     * Első sikeres lekérdezéskor a meglévő foglalások nem okoznak felugró értesítést.
     */
    private void checkAdminNotifications() {
        if (!"admin".equals(role) || token == null || notificationBusy) return;
        notificationBusy = true;
        final String currentToken = token;
        new SwingWorker<Map<String, Object>, Void>() {
            @Override protected Map<String, Object> doInBackground() {
                Map<String, Object> checks = new HashMap<>();
                try {
                    checks.put("reservations", api.request("GET", "/admin/reservations", null, currentToken));
                } catch (Exception ignored) { /* API vagy hálózati hiba esetén nincs téves felugró ablak. */ }
                try {
                    checks.put("messages", api.request("GET", "/admin/messages?archived=0", null, currentToken));
                } catch (Exception ignored) { }
                return checks;
            }
            @Override protected void done() {
                notificationBusy = false;
                if (!"admin".equals(role) || token == null || !token.equals(currentToken)) return;
                try {
                    Map<String, Object> results = get();
                    if (results.containsKey("reservations")) processReservationNotifications(results.get("reservations"));
                    if (results.containsKey("messages")) processMessageNotifications(results.get("messages"));
                    updateNotificationIndicators();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ignored) { }
            }
        }.execute();
    }

    private void processReservationNotifications(Object response) {
        List<Map<String, Object>> reservations = objects(map(response).get("data"));
        Set<String> currentPending = new HashSet<>();
        Map<String, Object> firstNew = null;
        int added = 0;
        for (Map<String, Object> row : reservations) {
            if (!"pending".equals(str(row.get("status")))) continue;
            String id = str(row.get("id"));
            currentPending.add(id);
            if (reservationBaseline && !knownPendingReservations.contains(id)) {
                unseenReservations.add(id);
                added++;
                if (firstNew == null) firstNew = row;
            }
        }
        // A már lezárt (vagy a lapozásból kikerült) foglalás ne tartson fenn régi jelzést.
        unseenReservations.retainAll(currentPending);
        knownPendingReservations.clear();
        knownPendingReservations.addAll(currentPending);
        boolean wasInitialized = reservationBaseline;
        reservationBaseline = true;
        if (wasInitialized && added > 0) {
            startNotificationFlash();
            String detail = added == 1 && firstNew != null
                    ? str(firstNew.get("game_title")) + "  •  " + str(firstNew.get("player_name"))
                    : added + " új játékfoglalás érkezett";
            showNotificationToast("ÚJ FOGLALÁS", detail, "reservations", GOLD);
        }
    }

    private void processMessageNotifications(Object response) {
        List<Map<String, Object>> messages = objects(map(response).get("data"));
        Set<String> currentUnread = new HashSet<>();
        Map<String, Object> firstNew = null;
        int added = 0;
        for (Map<String, Object> row : messages) {
            // Admin által küldött és már elolvasott üzenet nem számít új beérkezőnek.
            if (!"user".equals(str(row.get("sender_role"))) || row.get("admin_read_at") != null) continue;
            String id = str(row.get("id"));
            currentUnread.add(id);
            if (messageBaseline && !knownUnreadMessages.contains(id)) {
                added++;
                if (firstNew == null) firstNew = row;
            }
        }
        unreadMessages = currentUnread.size();
        knownUnreadMessages.clear();
        knownUnreadMessages.addAll(currentUnread);
        boolean wasInitialized = messageBaseline;
        messageBaseline = true;
        if (wasInitialized && added > 0) {
            startNotificationFlash();
            String detail = added == 1 && firstNew != null
                    ? "Üzenet érkezett: " + str(firstNew.get("player_name"))
                    : added + " új játékosüzenet érkezett";
            showNotificationToast("OLVASATLAN ÜZENET", detail, "messages", GREEN);
        }
    }

    private void updateNotificationIndicators() {
        for (Map.Entry<String, List<NavButton>> entry : navigationButtons.entrySet()) {
            int count = "messages".equals(entry.getKey()) ? unreadMessages
                      : "reservations".equals(entry.getKey()) ? unseenReservations.size() : 0;
            for (NavButton b : entry.getValue()) {
                b.setNotification(count, notificationPulse && count > 0);
            }
        }
    }

    private void startNotificationFlash() {
        notificationFlashTicks = 12;
        notificationPulse = true;
        notificationFlash.start();
        updateNotificationIndicators();
    }

    private void tickNotificationFlash() {
        notificationFlashTicks--;
        notificationPulse = !notificationPulse;
        updateNotificationIndicators();
        if (notificationFlashTicks <= 0) {
            notificationFlash.stop();
            notificationPulse = false;
            updateNotificationIndicators();
        }
    }

    private void resetAdminNotifications() {
        notificationFlash.stop();
        notificationBusy = false;
        notificationPulse = false;
        notificationFlashTicks = 0;
        reservationBaseline = false;
        messageBaseline = false;
        knownPendingReservations.clear();
        unseenReservations.clear();
        knownUnreadMessages.clear();
        unreadMessages = 0;
        if (notificationToast != null) {
            notificationToast.dispose(); notificationToast = null;
        }
        updateNotificationIndicators();
    }

    /** Rövid, kattintható értesítés az alkalmazás jobb alsó sarkában. */
    private void showNotificationToast(String title, String detail, String destination, Color accent) {
        if (!isShowing()) return;
        if (notificationToast != null) notificationToast.dispose();
        final JWindow popup = new JWindow(this);
        notificationToast = popup;
        RoundedPanel background = new RoundedPanel(SIDEBAR, accent, 18);
        background.setBorder(new EmptyBorder(15, 17, 15, 15));
        background.setLayout(new BorderLayout(9, 8));
        JLabel heading = label(title, accent, new Font("Segoe UI", Font.BOLD, 14));
        background.add(heading, BorderLayout.NORTH);
        JTextArea description = textArea(2);
        description.setText(detail);
        description.setEditable(false);
        description.setOpaque(false);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setBorder(null);
        background.add(description, BorderLayout.CENTER);
        NeonButton open = new NeonButton("MEGNYITÁS", false);
        open.addActionListener(e -> {
            popup.dispose();
            if ("messages".equals(destination)) showAdminMessages();
            else showAdminReservations();
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false); actions.add(open);
        background.add(actions, BorderLayout.SOUTH);
        popup.setContentPane(background);
        popup.setSize(365, 152);
        popup.setFocusableWindowState(false);
        try {
            Point origin = getLocationOnScreen();
            popup.setLocation(origin.x + getWidth() - popup.getWidth() - 24,
                    origin.y + getHeight() - popup.getHeight() - 34);
        } catch (IllegalComponentStateException ignored) { return; }
        popup.setVisible(true);
        javax.swing.Timer hide = new javax.swing.Timer(7200, e -> {
            if (popup.isDisplayable()) popup.dispose();
            if (notificationToast == popup) notificationToast = null;
        });
        hide.setRepeats(false);
        hide.start();
    }

    private void task(String doing, Callable<Object> work, Consumer<Object> done, Runnable failure) {
        task(doing, work, done, failure, cause -> {});
    }
    private void task(String doing, Callable<Object> work, Consumer<Object> done, Runnable failure,
                      Consumer<Throwable> onFailure) {
        status.setText("▸ " + doing);
        new SwingWorker<Object, Void>() {
            @Override protected Object doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                try { done.accept(get()); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); failure.run(); error("A művelet megszakadt.");
                } catch (ExecutionException e) {
                    failure.run();
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    onFailure.accept(cause);
                    error(cause.getMessage() == null ? "Ismeretlen hiba." : cause.getMessage());
                }
            }
        }.execute();
    }

    private void error(String message) {
        status.setText("✕ HIBA: " + message);
        arcadeNotice("HIBA", message);
    }
    private void notifyUser(String message) {
        arcadeNotice("RETRO ARCADE", message);
    }

    private static String jstr(String value) { return "\"" + Json.escape(value.trim()) + "\""; }
    private static String jnullable(String value) { return value.trim().isEmpty() ? "null" : jstr(value); }
    private static int integer(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }
    private static String str(Object value) { return value == null ? "–" : value.toString(); }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?>)) throw new IllegalArgumentException("Hibás JSON-objektum a szervertől.");
        return (Map<String, Object>) value;
    }
    private static List<Map<String, Object>> objects(Object value) {
        if (!(value instanceof List<?> values)) throw new IllegalArgumentException("Hibás JSON-lista a szervertől.");
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : values) result.add(map(item));
        return result;
    }
    private static void installArcadeTheme() {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); }
        catch (Exception ignored) { }
        Object[][] palette = {
            {"Panel.background", SIDEBAR}, {"Viewport.background", FIELD},
            {"Table.background", FIELD}, {"Table.foreground", WHITE},
            {"Table.selectionBackground", GREEN2}, {"Table.selectionForeground", WHITE},
            {"TableHeader.background", CARD}, {"TableHeader.foreground", GREEN},
            {"ScrollPane.background", SIDEBAR}, {"ScrollBar.background", SIDEBAR},
            {"ScrollBar.thumb", LINE}, {"ScrollBar.track", FIELD},
            {"TextField.background", FIELD}, {"TextField.foreground", WHITE},
            {"TextArea.background", FIELD}, {"TextArea.foreground", WHITE},
            {"TextPane.background", FIELD}, {"TextPane.foreground", WHITE},
            {"PasswordField.background", FIELD}, {"PasswordField.foreground", WHITE},
            {"OptionPane.background", SIDEBAR}, {"OptionPane.messageForeground", WHITE},
            {"Button.background", CARD}, {"Button.foreground", WHITE},
            {"CheckBox.background", SIDEBAR}, {"CheckBox.foreground", WHITE},
            {"ComboBox.background", FIELD}, {"ComboBox.foreground", WHITE},
            {"List.background", FIELD}, {"List.foreground", WHITE},
            {"Label.foreground", WHITE}, {"Separator.foreground", LINE},
            {"ToolTip.background", CARD}, {"ToolTip.foreground", GREEN},
            {"control", SIDEBAR}, {"text", WHITE}, {"nimbusBase", CARD}
        };
        for (Object[] pair : palette) UIManager.put(pair[0], pair[1]);
    }

    private static List<Image> brandIcons() {
        if (brandIcon == null) {
            try (java.io.InputStream in = RetroClient.class.getResourceAsStream("/assets/retro-control.png")) {
                if (in != null) brandIcon = ImageIO.read(in);
            } catch (IOException ignored) { }
            if (brandIcon == null) {
                try { brandIcon = ImageIO.read(new File("assets/retro-control.png")); }
                catch (IOException ignored) { }
            }
        }
        if (brandIcon == null) return Collections.emptyList();
        List<Image> icons = new ArrayList<>();
        for (int px : new int[]{16, 24, 32, 48, 64, 128, 256})
            icons.add(brandIcon.getScaledInstance(px, px, Image.SCALE_SMOOTH));
        return icons;
    }

    private static JScrollPane styledScroll(Component content) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.getViewport().setBackground(FIELD);
        scroll.setBackground(FIELD);
        // A régies, négyszögletes Windows keret helyett a körülötte lévő kártya rajzol keretet.
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        scroll.getVerticalScrollBar().setUI(arcadeScrollUi());
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(9, 0));
        scroll.getHorizontalScrollBar().setUI(arcadeScrollUi());
        return scroll;
    }

    /** Az archívum, a foglalások, a kölcsönzések és a játékoslista egységes kártyája. */
    private static JPanel tableCard(JScrollPane scroll) {
        RoundedPanel card = new RoundedPanel(new Color(9, 31, 38), new Color(40, 102, 96), 24);
        card.setLayout(new BorderLayout());
        card.setBorder(new EmptyBorder(7, 9, 7, 9));
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(FIELD);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    /** Egységes fejléc, következetes margókkal és rekord-számlálóval. */
    private static JPanel sectionHeader(String title, int count, String subtitle) {
        JPanel panel = new JPanel(new BorderLayout(12, 8));
        panel.setOpaque(false);
        JPanel copy = new JPanel();
        copy.setOpaque(false);
        copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
        JLabel heading = label(title, WHITE, new Font("Segoe UI", Font.BOLD, 24));
        String iconName = title.startsWith("FOGLALÁS") ? "calendar"
                : title.startsWith("KÖLCSÖNZ") ? "loan" : "users";
        heading.setIcon(new MenuIcon(iconName));
        heading.setIconTextGap(13);
        copy.add(heading);
        copy.add(Box.createVerticalStrut(6));
        copy.add(label(subtitle, MUTED, new Font("Segoe UI", Font.PLAIN, 12)));
        panel.add(copy, BorderLayout.CENTER);
        RoundedPanel counter = new RoundedPanel(new Color(17, 63, 60), new Color(43, 127, 109), 18);
        counter.setLayout(new BorderLayout());
        counter.setBorder(new EmptyBorder(9, 15, 9, 15));
        counter.add(label(count + " REKORD", WHITE, BOLD));
        panel.add(counter, BorderLayout.EAST);
        return panel;
    }

    /** Lekerekített műveleti sáv, a gombok eredeti eseménykezelőit megtartva. */
    private static JPanel actionCard() {
        RoundedPanel panel = new RoundedPanel(new Color(9, 31, 38), new Color(35, 85, 82), 20);
        panel.setLayout(new FlowLayout(FlowLayout.RIGHT, 10, 9));
        panel.setBorder(new EmptyBorder(1, 10, 1, 10));
        return panel;
    }

    /** Az adat csak a megjelenítéshez alakul át, az API felé az eredeti objektum marad. */
    private static String friendlyTableValue(String key, Object value) {
        if ("is_suspended".equals(key))
            return Boolean.TRUE.equals(value) ? "LETILTVA" : "AKTÍV";
        if (value == null) return "—";
        if (value instanceof Boolean b) return b ? "Igen" : "Nem";
        if ("status".equals(key)) {
            return switch (str(value).toLowerCase(Locale.ROOT)) {
                case "pending" -> "Függőben";
                case "active" -> "Aktív";
                case "collected" -> "Átvéve";
                case "returned" -> "Visszahozva";
                case "cancelled", "canceled" -> "Lemondva";
                case "expired" -> "Lejárt";
                default -> str(value);
            };
        }
        if (key.endsWith("_at") && value instanceof String raw) {
            try {
                return convertDisplayTimestamp(raw);
            } catch (Exception ignored) { /* Ismeretlen időformátum: eredeti adat marad. */ }
        }
        return str(value);
    }

    /** Kártyákhoz illő, csíkos és keret nélküli adattábla. */
    private static JTable modernTable(DefaultTableModel model) {
        JTable grid = new JTable(model) {
            @Override public Component prepareRenderer(javax.swing.table.TableCellRenderer renderer, int row, int col) {
                Component component = super.prepareRenderer(renderer, row, col);
                if (!isCellSelected(row, col)) {
                    component.setBackground(row % 2 == 0 ? new Color(11, 36, 43) : new Color(15, 43, 48));
                    if (!(component instanceof StatusBadgeRenderer)) component.setForeground(WHITE);
                }
                if (component instanceof JComponent cell) {
                    if (!(component instanceof StatusBadgeRenderer))
                        cell.setBorder(new EmptyBorder(0, 13, 0, 10));
                    Object value = getValueAt(row, col);
                    cell.setToolTipText(value == null ? null : value.toString());
                }
                return component;
            }
        };
        grid.setFont(UI_FONT);
        grid.setRowHeight(39);
        grid.setForeground(WHITE);
        grid.setBackground(FIELD);
        grid.setSelectionBackground(new Color(20, 112, 96));
        grid.setSelectionForeground(WHITE);
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.setShowGrid(false);
        grid.setIntercellSpacing(new Dimension(0, 0));
        grid.setFillsViewportHeight(true);
        grid.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        grid.setBorder(null);
        styleTableHeader(grid);
        for (int i = 0; i < grid.getColumnCount(); i++) {
            if ("ÁLLAPOT".equalsIgnoreCase(grid.getColumnName(i))) {
                grid.getColumnModel().getColumn(i).setCellRenderer(new StatusBadgeRenderer());
            }
        }
        return grid;
    }

    /** Egységes kis menügomb a táblázatok jobb szélén. A kattintást a táblázat kezeli. */
    private static final class MoreActionsRenderer extends DefaultTableCellRenderer {
        MoreActionsRenderer() { setOpaque(false);setHorizontalAlignment(SwingConstants.CENTER);setBorder(null); }
        @Override public Component getTableCellRendererComponent(JTable grid,Object value,
                boolean selected,boolean focus,int row,int column) {
            super.getTableCellRendererComponent(grid,"",selected,focus,row,column);
            setOpaque(false); return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g=(Graphics2D)graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            // A sor háttérszíne végig fusson a hárompontos gomb mögött is.
            g.setColor(getBackground());g.fillRect(0,0,getWidth(),getHeight());
            int w=34,h=24,x=(getWidth()-w)/2,y=(getHeight()-h)/2;
            g.setColor(new Color(11,63,70));g.fillRoundRect(x,y,w,h,17,17);
            g.setColor(new Color(37,131,119));g.drawRoundRect(x,y,w-1,h-1,17,17);
            g.setColor(WHITE);
            for(int i=0;i<3;i++) g.fillOval(x+11+6*i,y+11,3,3);
            g.dispose();
        }
    }

    /** A táblázatban a játékos és a dátum előtt sem Unicode, hanem igazi PNG ikon látható. */
    private static final class IllustratedCellRenderer extends DefaultTableCellRenderer {
        private final Icon picture;
        IllustratedCellRenderer(String type) {
            picture = new MenuIcon(type);
            setHorizontalAlignment(SwingConstants.LEFT);
            setIconTextGap(7);
        }
        @Override public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focus, row, column);
            boolean empty = value == null || "—".equals(String.valueOf(value));
            setIcon(empty ? null : picture);
            setFont(UI_FONT);
            setForeground(WHITE);
            return this;
        }
    }

    /** Egyenletes méretű státuszcímke; nem gomb és nem lóg ki a táblázatból. */
    private static final class StatusBadgeRenderer extends DefaultTableCellRenderer {
        private Color badgeColor = MUTED;
        private String title = "";
        StatusBadgeRenderer() {
            setOpaque(false);
            setHorizontalAlignment(SwingConstants.CENTER);
            setFont(new Font("Segoe UI", Font.BOLD, 13));
            setBorder(null);
        }
        @Override public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focus, row, column);
            title = value == null ? "—" : String.valueOf(value);
            badgeColor = statusTone(title);
            setText(title);
            setForeground(badgeColor);
            setOpaque(false);
            return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // Az állapotoszlop ne legyen külön sötét blokk: ugyanaz a sorháttér.
            g.setColor(getBackground());g.fillRect(0,0,getWidth(),getHeight());
            int pillWidth = Math.min(getWidth() - 12, 135);
            int h = Math.min(getHeight() - 10, 29);
            int x = (getWidth() - pillWidth) / 2;
            int y = (getHeight() - h) / 2;
            if (pillWidth >= 40 && h > 10) {
                g.setColor(new Color(badgeColor.getRed(), badgeColor.getGreen(), badgeColor.getBlue(), 33));
                g.fillRoundRect(x, y, pillWidth, h, 17, 17);
                g.setColor(new Color(badgeColor.getRed(), badgeColor.getGreen(), badgeColor.getBlue(), 165));
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(x, y, pillWidth - 1, h - 1, 17, 17);
                g.setColor(badgeColor);
                g.setStroke(new BasicStroke(1.7f));
                String st = normalizedSearch(title);
                if (st.equals("atveve") || st.equals("aktiv") || st.equals("foglalhato") || st.equals("visszahozva")) {
                    g.drawLine(x + 9, y + h / 2, x + 12, y + h / 2 + 3);
                    g.drawLine(x + 12, y + h / 2 + 3, x + 17, y + h / 2 - 4);
                } else if (st.equals("fuggoben") || st.equals("lefoglalva")) {
                    g.drawOval(x + 9, y + h / 2 - 5, 10, 10);
                    g.drawLine(x + 14, y + h / 2, x + 14, y + h / 2 - 3);
                } else {
                    g.fillOval(x + 12, y + h / 2 - 3, 6, 6);
                }
                g.setFont(getFont());
                FontMetrics fm = g.getFontMetrics();
                String visible = title;
                while (!visible.isEmpty() && fm.stringWidth(visible) > pillWidth - 31)
                    visible = visible.substring(0, visible.length() - 1);
                int textX = x + 23 + Math.max(0, (pillWidth - 28 - fm.stringWidth(visible)) / 2);
                g.drawString(visible, textX, y + (h + fm.getAscent() - fm.getDescent()) / 2);
            }
            g.dispose();
        }
    }

    private static Color statusTone(String status) {
        String s = normalizedSearch(status);
        if (s.equals("fuggoben") || s.equals("lefoglalva")) return GOLD;
        if (s.equals("lejart")) return new Color(240, 149, 89);
        if (s.equals("atveve") || s.equals("visszahozva") || s.equals("aktiv") || s.equals("foglalhato")) return GREEN;
        if (s.equals("lemondva") || s.equals("letiltva") || s.equals("inaktiv")) return ROSE;
        if (s.equals("kolcsonzes alatt") || s.equals("kikolcsonozve")) return INFO_BLUE;
        return MUTED;
    }

    private static BasicScrollBarUI arcadeScrollUi() {
        return new BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() { thumbColor = LINE; trackColor = SIDEBAR; }
            @Override protected JButton createDecreaseButton(int o) { return noScrollArrow(); }
            @Override protected JButton createIncreaseButton(int o) { return noScrollArrow(); }
            private JButton noScrollArrow() { JButton b = new JButton(); b.setPreferredSize(new Dimension(0,0)); return b; }
        };
    }

    private static void styleTableHeader(JTable grid) {
        grid.getTableHeader().setPreferredSize(new Dimension(10, 38));
        grid.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer head = new DefaultTableCellRenderer();
        head.setBackground(new Color(16, 60, 62));
        head.setForeground(GREEN);
        head.setFont(new Font("Segoe UI", Font.BOLD, 12));
        head.setBorder(new EmptyBorder(0, 8, 0, 8));
        grid.getTableHeader().setDefaultRenderer(head);
    }

    /**
     * Szöveg helyett tényleges grafikus piktogram. A korábbi Unicode-szimbólumok
     * (például ▤, ◫, ☷, ♙, ✎, 🎮) nem jelennek meg minden Windows betűkészleten.
     * A feliratokból eltávolítjuk a jelhelyettesítő karaktert és külön ImageIconra
     * cseréljük; így nincs több üres négyzet (tofu glyph).
     */
    private static final String OLD_GLYPHS = "▤▣◈★↪⚙♙✎✉◉✦◀▶☷↻⌕⚠✕⊘✓↶➤＋⊕◫●▸↩🎮×";
    private static String withoutGlyph(String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        int cp = text.codePointAt(0), after = Character.charCount(cp);
        if (OLD_GLYPHS.indexOf(cp) >= 0 && text.length() > after
                && Character.isWhitespace(text.charAt(after))) {
            text = text.substring(after).stripLeading();
        }
        // A nyílgombok is valódi piktogramot kapnak.
        if (text.endsWith("  ▶") || text.endsWith("  ◀")
                || text.endsWith("  ⌃") || text.endsWith("  ⌄")) text = text.substring(0, text.length()-3);
        return text;
    }
    private static String iconForText(String source) {
        if (source == null || source.isBlank()) return null;
        String t = java.text.Normalizer.normalize(source, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toUpperCase(java.util.Locale.ROOT);
        if (t.contains("SZUROK TORLESE")) return "filter";
        if (t.contains("TORL") || t.contains("DELETE")) return "trash";
        if (t.contains("TILTAS FELOLDASA")) return "check";
        if (t.contains("MEGSE") || t.contains("LEMOND") || t.contains("LETILT") || t.contains("TILTAS") || t.contains("INAKTIV")) return "cancel";
        if (t.contains("SZERKESZT") || t.contains("MODOSIT") || t.contains("FORMAZOTT")) return "edit";
        if (t.contains("KERES") && !t.contains("SZURO")) return "search";
        if (t.contains("SZURO") || t.contains("SZURES")) return "filter";
        if (t.contains("FRISSIT") || t.contains("VISSZAALLIT")) return "refresh";
        if (t.contains("KIVON") || t.contains("ARCHIVAL") || t.contains("KOLCSON") && t.contains("VISSZA")) return "archive";
        if (t.contains("MENTES") || t.contains("ROGZIT")) return "save";
        if (t.contains("UJ JATEK") || t.contains("HOZZAAD") || t.contains("FELVETEL")) return "plus";
        if (t.contains("JATEKOS") || t.contains("FELHASZNALO")) return "users";
        if (t.contains("FOGLAL") || t.contains("ATVETEL")) return "calendar";
        if (t.contains("KOLCSON") || t.contains("ELOZMENY")) return "loan";
        if (t.contains("UZENET") || t.contains("VALASZ")) return "mail";
        if (t.contains("SZERVER") || t.contains("KAPCSOLAT") || t.contains("API-")) return "server";
        if (t.contains("WEBOLDAL") || t.contains("NYILVANOSSAG")) return "globe";
        if (t.contains("NEVJEGY") || t.contains("SUGO") || t.contains("UTMUTATO")) return "help";
        if (t.contains("IDOZONA") || t.contains("ORA")) return "timezone";
        if (t.contains("BELEP") || t.contains("ADMIN MOD")) return "login";
        if (t.contains("KIJELENT") || t.contains("VISSZA A") || t.contains("VISSZA AZ")) return "logout";
        if (t.contains("KILEP") || t.contains("BEZAR")) return "exit";
        if (t.contains("AKTIV") || t.contains("ELERHETO") || t.contains("FOGLALHATO")
                || t.contains("RENDBEN") || t.contains("MEGEROSIT")) return "check";
        if (t.contains("ADATLAP") || t.contains("JATEK") || t.contains("ARCADE") || t.contains("RETRO COLLECTION")) return "games";
        if (t.contains("ELŐZŐ") || t.contains("ELOZO") || source.startsWith("◀")) return "back";
        if (t.contains("KOVETKEZO") || source.endsWith("▶")) return "logout";
        if (t.contains("FIGYELEM") || t.contains("HIBA")) return "warning";
        if (t.contains("MENU") || t.contains("KEZELES")) return "settings";
        if (source.startsWith("✓")) return "check";
        if (source.startsWith("⊘")) return "cancel";
        if (source.startsWith("▤") || source.startsWith("▣")) return "loan";
        if (source.startsWith("✎")) return "edit";
        if (source.startsWith("⚠")) return "warning";
        if (source.startsWith("★") || source.startsWith("🎮")) return "games";
        return null;
    }
    private static JLabel label(String text, Color color, Font font) {
        String clean = withoutGlyph(text);
        JLabel result = new JLabel(clean);
        if (!clean.equals(text)) {
            String symbol = iconForText(text);
            if (symbol != null) { result.setIcon(new MenuIcon(symbol)); result.setIconTextGap(7); }
        }
        result.setForeground(color); result.setFont(font); return result;
    }
    /** Finoman lekerekített, alapértelmezett Swing-függőség nélküli beviteli mezők. */
    private static JTextField input(int cols) {
        JTextField field = new JTextField(cols) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getClientProperty("loginEmbedded") == null) {
                    g.setColor(FIELD);
                    g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 12, 12);
                    g.setColor(hasFocus() ? GREEN : LINE);
                    g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 12, 12);
                }
                g.dispose();
                super.paintComponent(graphics);
                Object hint = getClientProperty("placeholder");
                if (hint instanceof String text && !text.isBlank() && getText().isEmpty()) {
                    Graphics2D p = (Graphics2D) graphics.create();
                    p.setColor(new Color(122, 161, 163));
                    p.setFont(getFont().deriveFont(Font.ITALIC));
                    FontMetrics fm = p.getFontMetrics();
                    p.drawString(text, 13, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                    p.dispose();
                }
            }
        };
        field.setFont(UI_FONT); field.setForeground(WHITE); field.setCaretColor(GREEN);
        field.setOpaque(false);
        field.setBackground(FIELD);
        field.setBorder(new EmptyBorder(10, 12, 10, 12));
        return field;
    }
    private static JPasswordField passwordInput() {
        JPasswordField f = new JPasswordField(25) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getClientProperty("loginEmbedded") == null) {
                    g.setColor(FIELD);
                    g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 12, 12);
                    g.setColor(hasFocus() ? GREEN : LINE);
                    g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 12, 12);
                }
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        f.setFont(UI_FONT); f.setForeground(WHITE); f.setCaretColor(GREEN);
        f.setOpaque(false); f.setBackground(FIELD);
        f.setBorder(new EmptyBorder(10, 12, 10, 12));
        return f;
    }
    private static JTextArea textArea(int rows) {
        JTextArea result = new JTextArea(rows, 30); result.setFont(UI_FONT);
        result.setBackground(FIELD); result.setForeground(WHITE); result.setCaretColor(GREEN);
        result.setLineWrap(true); result.setWrapStyleWord(true);
        result.setBorder(new EmptyBorder(10, 11, 10, 11));
        return result;
    }
    private static JPanel formBody() {
        JPanel panel = new JPanel(); panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(5, 5, 5, 5));
        return panel;
    }
    private static void fieldRow(JPanel panel, String heading, JComponent field) {
        JLabel title = label(heading, MUTED, new Font("Segoe UI", Font.BOLD, 12));
        if ("E-MAIL-CÍM".equals(heading)) { title.setIcon(new MenuIcon("mail")); title.setIconTextGap(9); }
        if ("JELSZÓ".equals(heading)) { title.setIcon(new MenuIcon("shield")); title.setIconTextGap(9); }
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(title); panel.add(Box.createVerticalStrut(5));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, field instanceof JScrollPane ? 92 : 42));
        if (field instanceof JScrollPane scroll) {
            scroll.setBorder(BorderFactory.createLineBorder(LINE));
            scroll.setPreferredSize(new Dimension(430, 92));
            scroll.getViewport().setBackground(FIELD);
        }
        panel.add(field); panel.add(Box.createVerticalStrut(14));
    }
    private JDialog dialog(String title, int width, int height) {
        JDialog d = new JDialog(this, title, Dialog.ModalityType.APPLICATION_MODAL);
        d.setUndecorated(true);
        // Windows Swing repaint fix: a translucent top-level window causes
        // stale compositing pixels to accumulate during hover/drag/repaint.
        // Opaque native window + internally rounded panels are GPU/HiDPI safe.
        d.setBackground(BG);
        d.getRootPane().setBackground(BG);
        d.getRootPane().setOpaque(true);
        d.getLayeredPane().setBackground(BG);
        d.setIconImages(brandIcons());
        d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        d.setSize(width, height); d.setLocationRelativeTo(this);
        // A natív ablaknak NINCS alpha-mask/shape: a lekerekítést csak
        // a belső Swing panelek rajzolják, elkerülve a Windows artefaktokat.
        d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        return d;
    }
    private static JPanel wrapDialog(JDialog window, JComponent child) {
        RoundedPanel wrapper = new RoundedPanel(SIDEBAR, new Color(42, 113, 105), 27);
        wrapper.setLayout(new BorderLayout(0, 15));
        wrapper.setBorder(new EmptyBorder(17, 22, 21, 22));
        JPanel header = new JPanel(new BorderLayout(12, 0)); header.setOpaque(false);
        JLabel logo = new JLabel();
        if (!brandIcons().isEmpty()) logo.setIcon(new ImageIcon(brandIcon.getScaledInstance(28, 28, Image.SCALE_SMOOTH)));
        header.add(logo, BorderLayout.WEST);
        header.add(label(window.getTitle().equals("ADMINISZTRÁTORI BELÉPÉS") ? "RETRO CONTROL  /  BELÉPÉS"
                : window.getTitle(), GREEN, new Font("Segoe UI", Font.BOLD, 14)), BorderLayout.CENTER);
        NeonButton close = new NeonButton("×", false);
        close.setPreferredSize(new Dimension(52, 35));
        close.addActionListener(e -> window.dispose());
        header.add(close, BorderLayout.EAST);
        final Point[] drag = {null};
        header.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { drag[0] = e.getPoint(); }
        });
        header.addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseDragged(MouseEvent e) {
                if (drag[0] == null) return;
                Point pos = e.getLocationOnScreen();
                window.setLocation(pos.x - drag[0].x, pos.y - drag[0].y);
            }
        });
        if (!window.getTitle().equals("ADMINISZTRÁTORI BELÉPÉS")
                && !window.getTitle().equals("JÁTÉKOS BELÉPÉS")) {
            wrapper.add(header, BorderLayout.NORTH);
        }
        wrapper.add(child, BorderLayout.CENTER);
        return wrapper;
    }

    /** Egységes, keskeny neon-kontúros, enyhén fénylő panel minden nézeten. */
    private static class RoundedPanel extends JPanel {
        private final Color fill, stroke;
        private final int radius;
        RoundedPanel(Color fill) { this(fill, LINE, 24); }
        RoundedPanel(Color fill, Color stroke, int radius) {
            this.fill = fill; this.stroke = stroke; this.radius = radius;
            setOpaque(false);
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = Math.max(1, getWidth()-4), h = Math.max(1, getHeight()-5);
            if (w < 5 || h < 5) {g.dispose(); return;}
            java.awt.geom.RoundRectangle2D shape = new RoundRectangle2D.Double(1,1,w,h,radius,radius);
            g.setColor(new Color(0,0,0,64));
            g.fillRoundRect(3,4,w,h,radius,radius);
            Color top = new Color(Math.min(255,fill.getRed()+3),Math.min(255,fill.getGreen()+8),
                    Math.min(255,fill.getBlue()+7),fill.getAlpha());
            g.setPaint(new GradientPaint(0,0,top,0,h,fill));
            g.fill(shape);
            Shape originalClip = g.getClip();
            g.clip(shape);
            g.setPaint(new GradientPaint(0,0,new Color(30,233,183,12),w*0.52f,h,new Color(0,0,0,0)));
            g.fillRect(0,0,w,h);
            g.setClip(originalClip);
            g.setColor(new Color(stroke.getRed(),stroke.getGreen(),stroke.getBlue(),Math.min(stroke.getAlpha(),185)));
            g.setStroke(new BasicStroke(1f));g.draw(shape);
            if (h > 35 && w > 70) {
                g.setColor(new Color(stroke.getRed(),stroke.getGreen(),stroke.getBlue(),38));
                g.drawLine(radius/2+6,3,w-radius/2,3);
            }
            g.dispose();
        }
    }


    private static JLabel footerTechnology(String type, String name) {
        JLabel result = new JLabel(name, new MenuIcon(type), SwingConstants.LEFT);
        result.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        result.setForeground(MUTED);
        result.setIconTextGap(6);
        return result;
    }
    private static JLabel footerDivider() {
        JLabel result = label("  │  ", new Color(65, 106, 115), new Font("Segoe UI", Font.PLAIN, 13));
        return result;
    }

    /** A PNG ikonok a JAR belsejéből jönnek; nincs szükség Windows-fontra vagy internetre. */
    private static final Map<String, BufferedImage> ARCADE_ICONS = new java.util.concurrent.ConcurrentHashMap<>();
    private static BufferedImage arcadeIcon(String type, String suffix) {
        if (type == null || type.isBlank()) return null;
        String key = type + suffix;
        BufferedImage previous = ARCADE_ICONS.get(key);
        if (previous != null) return previous;
        try (java.io.InputStream stream = RetroClient.class.getResourceAsStream("/assets/icons/"+key+".png")) {
            if (stream == null) return null;
            BufferedImage image = ImageIO.read(stream);
            if (image != null) ARCADE_ICONS.put(key, image);
            return image;
        } catch (IOException ignored) { return null; }
    }

    /** Neon PNG piktogramok, vektoros tartalék megjelenítéssel. */
    private static final class MenuIcon implements Icon {
        private final String type;
        MenuIcon(String type) { this.type = type; }
        @Override public int getIconWidth() { return 19; }
        @Override public int getIconHeight() { return 19; }
        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            boolean onMint = (c instanceof NeonButton n && n.primary && n.isEnabled()
                    && !n.danger && !n.amber) || (c instanceof AbstractButton b && b.isSelected());
            String tint = onMint ? "_dark" : c instanceof NavButton n && !n.top
                    && (n.systemAction || n.sessionAction) ? "_blue" : "";
            BufferedImage art = arcadeIcon(type, tint);
            if (art != null) {
                // A formák képek: a betűkészlet hiánya így már nem okozhat üres kockát.
                g.drawImage(art, -2, -2, 23, 23, null);
                g.dispose();
                return;
            }
            Color iconColor = GREEN;
            if (c instanceof NavButton nav && !nav.top) {
                if (nav.exitAction && nav.hovered) iconColor = new Color(226, 151, 152);
                else if (nav.systemAction || nav.sessionAction) iconColor = new Color(144, 187, 208);
            }
            g.setColor(c instanceof NeonButton n && n.primary && n.isEnabled() ? BG
                    : c instanceof AbstractButton b && b.isSelected() ? BG : iconColor);
            switch (type) {
                case "java" -> { // Kávéscsésze, Java-szimbólum (saját rajz)
                    g.drawArc(6, 1, 7, 7, 260, 145);
                    g.drawArc(4, 4, 8, 6, 250, 140);
                    g.drawRoundRect(2, 10, 12, 6, 3, 3);
                    g.drawArc(12, 11, 6, 5, 290, 220);
                    g.drawArc(1, 13, 16, 5, 185, 170);
                }
                case "laravel" -> { // kód/bekötés szimbólum
                    g.drawLine(7, 4, 3, 9); g.drawLine(3, 9, 7, 14);
                    g.drawLine(12, 4, 16, 9); g.drawLine(16, 9, 12, 14);
                    g.drawLine(11, 2, 8, 16);
                }
                case "mysql" -> { // adatbázis henger
                    g.drawOval(2, 2, 15, 5);
                    g.drawArc(2, 5, 15, 6, 180, 180);
                    g.drawArc(2, 10, 15, 6, 180, 180);
                    g.drawLine(2, 4, 2, 14); g.drawLine(17, 4, 17, 14);
                    g.drawArc(2, 11, 15, 6, 180, 180);
                }
                case "games" -> { g.drawRoundRect(2, 5, 15, 10, 4, 4); g.drawLine(5, 9, 9, 9); g.drawLine(7, 7, 7, 11); g.fillOval(12, 7, 3, 3); }
                case "plus" -> { g.drawRoundRect(2, 2, 15, 15, 3, 3); g.drawLine(9, 5, 9, 14); g.drawLine(5, 9, 14, 9); }
                case "calendar" -> { g.drawRoundRect(2, 4, 15, 13, 2, 2); g.drawLine(2, 8, 17, 8); g.drawLine(6, 2, 6, 6); g.drawLine(13, 2, 13, 6); g.fillOval(6, 11, 3, 3); }
                case "loan" -> { g.drawRoundRect(2, 3, 15, 13, 3, 3); g.drawLine(5, 8, 14, 8); g.drawLine(5, 12, 12, 12); }
                case "users" -> { g.drawOval(6, 2, 7, 7); g.drawArc(2, 9, 15, 12, 0, 180); }
                case "grid" -> { for(int row=0; row<2; row++) for(int col=0; col<2; col++)
                    g.drawRoundRect(2+col*9,2+row*9,6,6,1,1); }
                case "list" -> { for(int row=0; row<3; row++) {
                    g.fillOval(2,3+row*5,2,2); g.drawLine(7,4+row*5,17,4+row*5); } }
                case "mail" -> { g.drawRoundRect(1, 4, 17, 12, 2, 2); g.drawLine(2, 5, 9, 11); g.drawLine(9, 11, 17, 5); }
                case "globe" -> { g.drawOval(2, 2, 15, 15); g.drawOval(6, 2, 7, 15); g.drawLine(2, 9, 17, 9); }
                case "settings" -> { g.drawOval(3, 3, 13, 13); g.drawOval(7, 7, 5, 5); g.drawLine(9, 0, 9, 3); g.drawLine(9, 16, 9, 19); }
                case "timezone" -> { g.drawOval(2, 2, 15, 15); g.drawLine(9, 4, 9, 9); g.drawLine(9, 9, 14, 11); g.fillOval(8, 8, 3, 3); }
                case "help" -> { g.drawRoundRect(2, 3, 15, 14, 3, 3); g.drawArc(6, 5, 7, 6, 0, 170); g.drawLine(9, 11, 9, 12); g.fillOval(8, 14, 2, 2); }
                case "logout" -> { g.drawRoundRect(2, 3, 10, 13, 2, 2); g.drawLine(9, 9, 18, 9); g.drawLine(15, 6, 18, 9); g.drawLine(15, 12, 18, 9); }
                // Ajtóikon: saját rajzolású piktogram, külső képfájl nélkül.
                case "exit" -> {
                    g.drawRoundRect(2, 2, 15, 15, 1, 1);  // ajtókeret
                    g.drawLine(5, 3, 13, 5);             // ajtólap felső éle
                    g.drawLine(13, 5, 13, 14);           // ajtólap külső éle
                    g.drawLine(13, 14, 5, 16);           // ajtólap alsó éle
                    g.drawLine(5, 16, 5, 3);             // ajtólap belső éle
                    g.fillOval(10, 10, 2, 2);            // kilincs
                }
                case "eye" -> {
                    g.drawOval(1, 5, 17, 9);g.drawArc(1, 4, 17, 12, 0, 180);
                    g.fillOval(7, 7, 5, 5);
                }
                case "shield" -> { g.drawPolygon(new int[]{9,16,16,9,2}, new int[]{1,4,10,17,10}, 5); g.drawLine(6, 9, 8, 11); g.drawLine(8, 11, 13, 6); }
                default -> { g.drawOval(3, 3, 13, 13); g.drawString("?", 7, 14); }
            }
            g.dispose();
        }
    }

    private static final class NavButton extends JButton {
        private boolean hovered;
        private final boolean top;
        private final boolean exitAction;
        private final boolean systemAction;
        private final boolean sessionAction;
        private int alertCount;
        private boolean alertPulse;
        void setNotification(int count, boolean pulse) {
            alertCount = Math.max(0, count);
            alertPulse = pulse;
            setToolTipText(alertCount > 0 ? alertCount + " új vagy olvasatlan elem" : null);
            repaint();
        }
        NavButton(String text, String symbol, boolean top) {
            super(text, new MenuIcon(symbol));
            this.top = top;
            this.exitAction = "exit".equals(symbol);
            this.systemAction = !top && ("settings".equals(symbol)
                    || "timezone".equals(symbol) || "help".equals(symbol));
            this.sessionAction = !top && ("logout".equals(symbol) || "exit".equals(symbol));
            setFont(new Font("Segoe UI", Font.BOLD, top ? 11 : 13));
            setForeground(WHITE);
            setIconTextGap(top ? 8 : 13);
            setHorizontalAlignment(SwingConstants.LEFT);
            setMargin(new Insets(8, 11, 8, 11));
            setBorder(new EmptyBorder(8, top ? 12 : 14, 8, top ? 12 : 14));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(top ? getFontMetrics(getFont()).stringWidth(text) + 62 : 215, 42));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // Kilépés: normál állapotban a többi menügombbal egyező szín,
            // egérre pedig visszafogott, enyhén bordós kiemelés.
            Color background = isSelected() ? GREEN
                    : exitAction && hovered ? new Color(71, 41, 48)
                    : alertPulse && alertCount > 0 ? new Color(27, 105, 94)
                    : (systemAction || sessionAction) && hovered ? new Color(39, 72, 90)
                    : systemAction || sessionAction ? new Color(23, 45, 59)
                    : hovered ? new Color(25, 74, 73) : new Color(13, 46, 53);
            g.setPaint(new GradientPaint(0, 0, background.brighter(), 0, getHeight(), background));
            g.fillRoundRect(1, 1, getWidth()-3, getHeight()-3, 11, 11);
            if (isSelected()) {
                g.setColor(new Color(5, 78, 62));
                g.drawRoundRect(1, 1, getWidth()-3, getHeight()-3, 11, 11);
            } else if (exitAction && hovered) {
                g.setColor(new Color(115, 64, 70));
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(1, 1, getWidth()-3, getHeight()-3, 11, 11);
            }
            g.dispose();
            setForeground(isSelected() ? BG : WHITE);
            super.paintComponent(graphics);
            if (alertCount > 0) {
                Graphics2D badge = (Graphics2D) graphics.create();
                badge.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int diameter = alertPulse ? 18 : 13;
                int x = getWidth() - diameter - 11;
                int y = (getHeight() - diameter) / 2;
                badge.setColor(alertPulse ? GOLD : GREEN);
                badge.fillOval(x, y, diameter, diameter);
                badge.setColor(new Color(5, 28, 27));
                badge.setStroke(new BasicStroke(1.3f));
                badge.drawOval(x, y, diameter, diameter);
                badge.dispose();
            }
        }
    }

    private static final class NeonButton extends JButton {
        private final boolean primary;
        private boolean hover;
        private boolean danger;
        private boolean softDanger;
        private boolean amber;
        NeonButton dangerStyle() { danger = true; repaint(); return this; }
        NeonButton softDangerStyle() { softDanger = true; repaint(); return this; }
        NeonButton amberStyle() { amber = true; repaint(); return this; }
        @Override public void setText(String caption) {
            String clean = withoutGlyph(caption);
            super.setText(clean);
            setToolTipText(clean);
            String symbol = iconForText(caption);
            if (symbol != null) {
                setIcon(new MenuIcon(symbol));
                setIconTextGap(7);
                setHorizontalAlignment(SwingConstants.CENTER);
            }
            // Egy megváltozott felirat (például JÁTÉK ADATLAPJA -> JÁTÉK
            // SZERKESZTÉSE) ne maradjon a korábbi rövidebb gombszélességben.
            if (getParent() != null && getFont() != null && getPreferredSize() != null) {
                int needed = getFontMetrics(getFont()).stringWidth(clean)
                        + (getIcon() == null ? 34 : 62);
                Dimension current = getPreferredSize();
                if (needed > current.width) setPreferredSize(new Dimension(needed, current.height));
            }
        }
        NeonButton compact() {
            setFont(new Font("Segoe UI", Font.BOLD, 12));
            setMargin(new Insets(5, 10, 5, 10));
            setPreferredSize(new Dimension(Math.max(86,
                    getFontMetrics(getFont()).stringWidth(getText()) + (getIcon()==null ? 26 : 48)), 33));
            return this;
        }
        NeonButton(String text, boolean primary) {
            super(text); this.primary = primary;
            setForeground(primary ? BG : WHITE);
            setFont(new Font("Segoe UI", Font.BOLD, 12));
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(10, 16, 10, 16));
            setPreferredSize(new Dimension(Math.max(100, getFontMetrics(getFont()).stringWidth(getText())+(getIcon()==null ? 40 : 58)), 40));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean enabled = isEnabled();
            Color fill = !enabled ? new Color(33, 56, 59) :
                    danger ? (hover ? new Color(141, 45, 53) : new Color(89, 28, 39)) :
                    softDanger ? (hover ? new Color(98, 50, 64) : new Color(62, 37, 47)) :
                    amber ? (hover ? new Color(151, 110, 40) : new Color(86, 62, 29)) :
                    primary ? (hover ? new Color(129, 255, 210) : GREEN) :
                    (hover ? new Color(32, 105, 95) : new Color(18, 61, 66));
            d.setColor(new Color(0, 0, 0, 80));
            d.fillRoundRect(1, 4, getWidth()-2, getHeight()-5, 14, 14);
            if (enabled && (primary || danger || amber)) {
                d.setColor(new Color(fill.getRed(),fill.getGreen(),fill.getBlue(),30));
                d.fillRoundRect(0, 0, getWidth()-1, getHeight()-2, 16, 16);
            }
            d.setPaint(new GradientPaint(0, 1, fill.brighter(), 0, Math.max(5, getHeight()-6), fill));
            d.fillRoundRect(1, 1, getWidth()-2, getHeight()-5, 13, 13);
            d.setColor(enabled ? (danger ? new Color(236, 98, 108) : softDanger
                    ? new Color(144, 82, 94) : amber ? GOLD : primary ? GREEN : LINE)
                    : new Color(40, 69, 71));
            d.setStroke(new BasicStroke(1f));
            d.drawRoundRect(1, 1, getWidth()-2, getHeight()-5, 12, 12);
            d.dispose();
            setForeground(!enabled ? new Color(129, 153, 154) : danger ? WHITE : amber ? GOLD
                    : primary ? BG : WHITE);
            super.paintComponent(g);
        }
    }

    private static JPanel loginInputBox(JTextField input, String icon) {
        RoundedPanel wrapper=new RoundedPanel(new Color(6,25,32),new Color(40,129,114),18);
        wrapper.setLayout(new BorderLayout(8,0));
        wrapper.setBorder(new EmptyBorder(4,11,4,10));
        JLabel symbol=new JLabel(new MenuIcon(icon));symbol.setPreferredSize(new Dimension(25,36));
        wrapper.add(symbol,BorderLayout.WEST);
        input.putClientProperty("loginEmbedded",Boolean.TRUE);
        input.setBorder(new EmptyBorder(4,6,4,6));
        input.setPreferredSize(new Dimension(185,38));
        wrapper.add(input,BorderLayout.CENTER);
        return wrapper;
    }

    /** A játékos belépés jobb oldali képe finoman összeolvad a valódi Swing űrlappal. */
    private static final class LoginSplitPanel extends RoundedPanel {
        private Image backgroundArt;
        LoginSplitPanel() {
            super(new Color(8, 32, 38), new Color(39, 144, 126), 25);
            try (java.io.InputStream in = RetroClient.class.getResourceAsStream("/assets/login-player-art.jpg")) {
                if (in != null) backgroundArt = ImageIO.read(in);
            } catch (IOException ignored) { }
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (backgroundArt == null) return;
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setClip(new RoundRectangle2D.Double(2, 2, w-5, h-6, 25, 25));
            int imgW = (int)(h * (double)backgroundArt.getWidth(null) / backgroundArt.getHeight(null));
            int paintW = Math.max(290, Math.min(imgW, w / 2));
            g.drawImage(backgroundArt, w - paintW - 2, 4, paintW, h - 9, null);
            g.setPaint(new GradientPaint(w * .47f, 0, new Color(8,32,38,245), w*.69f, 0,
                    new Color(8,32,38,0)));
            g.fillRect((int)(w*.45), 3, (int)(w*.27), h - 7);
            g.dispose();
        }
    }

    /** Kizárólag dekoratív, lokálisan csomagolt grafika; minden mező és gomb valódi Swing elem. */
    private static final class ArcadeArtBanner extends RoundedPanel {
        private Image artwork;
        ArcadeArtBanner(String path, int radius) {
            super(new Color(10, 34, 41), LINE, radius);
            try (java.io.InputStream in = RetroClient.class.getResourceAsStream(path)) {
                if (in != null) artwork = ImageIO.read(in);
            } catch (IOException ignored) { }
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (artwork == null) return;
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setClip(new RoundRectangle2D.Double(1, 1, getWidth()-2, getHeight()-2, 20, 20));
            // Mindig a teljes látványtervi díszítőképet mutatjuk; a képen lévő felirat nem vágható le.
            g.drawImage(artwork,0,0,getWidth(),getHeight(),null);
            g.dispose();
        }
    }

    /** A belépés saját, offline csomagolt háttérrel jelenik meg. */
    private static final class LoginArtPanel extends RoundedPanel {
        private Image artwork;
        LoginArtPanel() {
            super(new Color(10, 36, 44), LINE, 20);
            try (java.io.InputStream stream = RetroClient.class.getResourceAsStream("/assets/retro-hero.jpg")) {
                if (stream != null) artwork = ImageIO.read(stream);
            } catch (IOException ignored) { /* Egyszínű panellel is használható. */ }
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (artwork == null) return;
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setClip(new RoundRectangle2D.Double(1, 1, getWidth()-2, getHeight()-2, 19, 19));
            int w = getWidth(), h = getHeight();
            double ratio = Math.max((double) w / artwork.getWidth(null), (double) h / artwork.getHeight(null));
            int aw = (int) (artwork.getWidth(null)*ratio), ah = (int)(artwork.getHeight(null)*ratio);
            g.drawImage(artwork, (w-aw)/2, (h-ah)/2, aw, ah, null);
            g.setPaint(new GradientPaint(0, 0, new Color(3, 19, 26, 245), w, 0,
                    new Color(7, 29, 37, 120)));
            g.fillRect(0, 0, w, h);
            g.dispose();
        }
    }

    private final class Hero extends JPanel {
        private Image art;
        Hero() {
            setOpaque(false);
            setLayout(new BorderLayout());
            setPreferredSize(new Dimension(10, 112));
            setBorder(new EmptyBorder(12, 24, 9, 24));
            try (java.io.InputStream in = RetroClient.class.getResourceAsStream("/assets/retro-hero.jpg")) {
                art = in == null ? ImageIO.read(new File("assets/retro-hero.jpg")) : ImageIO.read(in);
            } catch (IOException ex) { art = null; }
            JPanel copy = new JPanel(); copy.setOpaque(false);
            copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
            copy.add(label("★  1995 — 2012    /    THE RETRO COLLECTION", GOLD, new Font("Consolas", Font.BOLD, 12)));
            copy.add(Box.createVerticalStrut(8));
            copy.add(label("RETRO JÁTÉK KÖLCSÖNZŐ", GREEN, new Font("Segoe UI", Font.BOLD, 33)));
            copy.add(Box.createVerticalStrut(3));
            copy.add(label("RETRO CONTROL v" + APP_VERSION + "    •    JÁTÉKOK, AMIKRE MINDIG EMLÉKEZNI FOGUNK", WHITE,
                    new Font("Segoe UI", Font.BOLD, 12)));
            add(copy, BorderLayout.WEST);
            JPanel right = new JPanel(); right.setOpaque(false);
            right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
            JLabel prefix = clockZone;
            prefix.setAlignmentX(Component.RIGHT_ALIGNMENT);
            clock.setAlignmentX(Component.RIGHT_ALIGNMENT);
            identity.setFont(new Font("Segoe UI", Font.BOLD, 13));
            RoundedPanel accountBadge = new RoundedPanel(new Color(12, 46, 41, 235), new Color(53, 225, 176), 20);
            accountBadge.setLayout(new FlowLayout(FlowLayout.CENTER, 7, 5));
            accountBadge.setBorder(new EmptyBorder(1, 10, 1, 10));
            JLabel shield = new JLabel(new MenuIcon("shield"));
            shield.setToolTipText("Aktuális felhasználó");
            accountBadge.add(shield);
            accountBadge.add(identity);
            accountBadge.setAlignmentX(Component.RIGHT_ALIGNMENT);
            right.add(prefix); right.add(Box.createVerticalStrut(7));
            right.add(clock); right.add(Box.createVerticalStrut(10)); right.add(accountBadge);
            add(right, BorderLayout.EAST);
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape shape = new RoundRectangle2D.Double(0, 0, getWidth()-1, getHeight()-1, 25, 25);
            Shape originalClip = d.getClip();
            d.clip(shape);
            d.setColor(new Color(10, 31, 36)); d.fill(shape);
            if (art != null) {
                double scale = Math.max((double) getWidth() / art.getWidth(null), (double) getHeight() / art.getHeight(null));
                int w = (int)(art.getWidth(null) * scale);
                int h = (int)(art.getHeight(null) * scale);
                d.drawImage(art, (getWidth()-w)/2, (getHeight()-h)/2, w, h, null);
            }
            d.setPaint(new GradientPaint(0, 0, new Color(4, 20, 26, 237), getWidth() / 2f, 0,
                    new Color(6, 26, 32, 95)));
            d.fillRect(0, 0, getWidth(), getHeight());
            d.setClip(originalClip);
            d.setColor(new Color(57, 216, 165, 170)); d.draw(shape);
            d.dispose();
            super.paintComponent(g);
        }
    }

    private static final class ArcadeBackground extends JPanel {
        ArcadeBackground() { setOpaque(true); setBackground(BG); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D d = (Graphics2D) g.create();
            d.setPaint(new GradientPaint(0, 0, new Color(4, 23, 26), getWidth(), getHeight(), new Color(7, 13, 28)));
            d.fillRect(0, 0, getWidth(), getHeight());
            d.setColor(new Color(47, 216, 167, 12));
            for (int x=0; x<getWidth(); x+=38) d.drawLine(x, 0, x, getHeight());
            for (int y=0; y<getHeight(); y+=38) d.drawLine(0, y, getWidth(), y);
            d.setPaint(new RadialGradientPaint(getWidth()*0.88f, getHeight()*0.04f, 490f,
                    new float[]{0f,1f}, new Color[]{new Color(60, 220, 154, 33), new Color(0,0,0,0)}));
            d.fillRect(0,0,getWidth(),getHeight());
            d.dispose();
        }
    }

    private static final class Api {
        static final class RateLimitException extends IOException {
            final int seconds;
            RateLimitException(int seconds) {
                super("Túl sok hibás jelszavas próbálkozás. "
                    + "Helyes jelszóval azonnal beléphetsz. "
                    + "Újabb hibás próbához várj " + seconds + " másodpercet.");
                this.seconds = seconds;
            }
        }
        private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(7)).build();
        private volatile String base;
        Api(String apiBase) { base = normalizeApiUrl(apiBase); }
        String getBase() { return base; }
        void setBase(String apiBase) { base = normalizeApiUrl(apiBase); }
        Object request(String method, String path, String body, String bearer) throws IOException, InterruptedException {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .timeout(Duration.ofSeconds(18)).header("Accept", "application/json");
            if (bearer != null) request.header("Authorization", "Bearer " + bearer);
            if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method) || "DELETE".equals(method))
                request.header("Content-Type", "application/json; charset=utf-8")
                    .method(method, HttpRequest.BodyPublishers.ofString(body == null ? "{}" : body, StandardCharsets.UTF_8));
            else request.GET();
            HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 429) {
                int seconds = 60;
                try {
                    seconds = Integer.parseInt(response.headers().firstValue("Retry-After").orElse("60").trim());
                } catch (NumberFormatException ignored) { }
                throw new RateLimitException(Math.max(1, Math.min(3600, seconds)));
            }
            Object parsed;
            try { parsed = Json.parse(response.body()); }
            catch (RuntimeException ex) { throw new IOException("A szerver nem JSON-választ küldött (HTTP " + response.statusCode() + ")."); }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String message = "HTTP " + response.statusCode();
                if (parsed instanceof Map<?,?> map) {
                    if (map.get("message") instanceof String m) message = m;
                    if (map.get("errors") instanceof Map<?,?> fields && !fields.isEmpty()) {
                        Object first = fields.values().iterator().next();
                        if (first instanceof List<?> messages && !messages.isEmpty()) message = str(messages.get(0));
                    }
                }
                throw new IOException("HTTP " + response.statusCode() + ": " + message);
            }
            return parsed;
        }
    }

    /** Minimalista JSON feldolgozó a REST válaszokhoz (objektum/tömb/sztring/szám/bool/null). */
    static final class Json {
        private final String s;
        private int i;
        private Json(String text) { s = text; }
        static Object parse(String text) {
            Json parser = new Json(text);
            Object result = parser.value();
            parser.ws();
            if (parser.i != text.length()) throw new IllegalArgumentException("JSON vége után adat.");
            return result;
        }
        static String escape(String text) {
            StringBuilder sb = new StringBuilder();
            for (char c : text.toCharArray()) switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int)c));
                    else sb.append(c);
                }
            }
            return sb.toString();
        }
        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private char ch() { return i < s.length() ? s.charAt(i) : '\0'; }
        private void expect(char c) { ws(); if (ch() != c) throw new IllegalArgumentException("JSON: '"+c+"' hiányzik a(z) "+i+". helyen."); i++; }
        private Object value() {
            ws();
            char c = ch();
            if (c == '"') return string();
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == 't') return word("true", Boolean.TRUE);
            if (c == 'f') return word("false", Boolean.FALSE);
            if (c == 'n') return word("null", null);
            if (c == '-' || (c >= '0' && c <= '9')) return number();
            throw new IllegalArgumentException("JSON: hibás érték a(z) " + i + ". helyen.");
        }
        private Object word(String literal, Object result) {
            if (!s.startsWith(literal, i)) throw new IllegalArgumentException("JSON: hibás literál.");
            i += literal.length();
            return result;
        }
        private Map<String, Object> object() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            ws();
            if (ch() == '}') { i++; return map; }
            while (true) {
                ws();
                if (ch() != '"') throw new IllegalArgumentException("JSON: hiányzó kulcs.");
                String key = string();
                expect(':');
                map.put(key, value());
                ws();
                if (ch() == '}') { i++; return map; }
                expect(',');
            }
        }
        private List<Object> array() {
            expect('[');
            List<Object> list = new ArrayList<>();
            ws();
            if (ch() == ']') { i++; return list; }
            while (true) {
                list.add(value());
                ws();
                if (ch() == ']') { i++; return list; }
                expect(',');
            }
        }
        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (i >= s.length()) throw new IllegalArgumentException("JSON: hibás escape.");
                    char escaped = s.charAt(i++);
                    switch (escaped) {
                        case '"', '\\', '/' -> sb.append(escaped);
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'u' -> {
                            if (i + 4 > s.length()) throw new IllegalArgumentException("JSON: hiányzó unicode.");
                            sb.append((char)Integer.parseInt(s.substring(i, i + 4), 16)); i += 4;
                        }
                        default -> throw new IllegalArgumentException("JSON: ismeretlen escape.");
                    }
                } else {
                    if (c < 0x20) throw new IllegalArgumentException("JSON: vezérlőkarakter a sztringben.");
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("JSON: lezáratlan sztring.");
        }
        private Number number() {
            int start = i;
            if (ch() == '-') i++;
            if (ch() == '0') i++;
            else {
                if (ch() < '1' || ch() > '9') throw new IllegalArgumentException("JSON: hibás szám.");
                while (ch() >= '0' && ch() <= '9') i++;
            }
            if (ch() == '.') { i++; if (ch() < '0' || ch() > '9') throw new IllegalArgumentException("JSON: hibás tört."); while (ch() >= '0' && ch() <= '9') i++; }
            if (ch() == 'e' || ch() == 'E') {
                i++; if (ch() == '+' || ch() == '-') i++;
                if (ch() < '0' || ch() > '9') throw new IllegalArgumentException("JSON: hibás kitevő.");
                while (ch() >= '0' && ch() <= '9') i++;
            }
            String number = s.substring(start, i);
            if (number.contains(".") || number.contains("e") || number.contains("E")) {
                return Double.parseDouble(number);
            }
            return Long.parseLong(number);
        }
    }
}
