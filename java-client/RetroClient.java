import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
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
    private static final Color WHITE = new Color(231, 250, 244);
    private static final Color MUTED = new Color(149, 190, 185);
    private static final String APP_VERSION = "2.4.0";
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
    private final JPanel adminQuickActions = new JPanel(new GridLayout(2, 3, 9, 8));
    private JPanel adminQuickBlock;
    private final NeonButton catalogEdit = new NeonButton("SZERKESZTÉS", true);
    private final NeonButton catalogActive = new NeonButton("AKTIVÁLÁS / INAKTIVÁLÁS", false);
    private final NeonButton catalogNew = new NeonButton("ÚJ JÁTÉK", false);
    private final NeonButton catalogWithdraw = new NeonButton("JÁTÉK KIVONÁSA", false);
    private final NeonButton catalogDelete = new NeonButton("VÉGLEGES TÖRLÉS", false).dangerStyle();
    private final NeonButton catalogRefresh = new NeonButton("FRISSÍTÉS", false);


    private final DefaultTableModel inboxModel = new DefaultTableModel(
            new Object[]{"", "JÁTÉKOS", "IRÁNY", "IDŐPONT"}, 0) {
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
    private final JComboBox<String> catalogStatus = new JComboBox<>(new String[]{
        "Összes állapot", "Foglalható", "Lefoglalva", "Kikölcsönözve", "Inaktív"
    });
    private String catalogSortKey = "title";
    private String catalogSortDirection = "asc";
    private boolean catalogFiltersResetting = false;
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID", "JÁTÉK CÍME", "MŰFAJ", "PLATFORM", "ÉV", "ÁLLAPOT"}, 0) {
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
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1310, 840);
        setMinimumSize(new Dimension(1050, 680));
        setLocationRelativeTo(null);
        setContentPane(new ArcadeBackground());
        setLayout(new BorderLayout());

        JPanel content = new JPanel(new BorderLayout(17, 17));
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(20, 24, 20, 24));
        add(content, BorderLayout.CENTER);
        JPanel headerArea = new JPanel(new BorderLayout(0, 9));
        headerArea.setOpaque(false);
        headerArea.add(new Hero(), BorderLayout.NORTH);
        adminTopMenu.setOpaque(false);
        JScrollPane topScroll = new JScrollPane(adminTopMenu,
                JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        topScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, LINE));
        topScroll.setOpaque(false); topScroll.getViewport().setOpaque(false);
        topScroll.getHorizontalScrollBar().setUnitIncrement(22);
        topScroll.getHorizontalScrollBar().setUI(arcadeScrollUi());
        topScroll.setPreferredSize(new Dimension(1, 57));
        headerArea.add(topScroll, BorderLayout.SOUTH);
        topBarScroll = topScroll;
        content.add(headerArea, BorderLayout.NORTH);

        JPanel work = new JPanel(new BorderLayout(17, 0));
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
        credit.add(label("Készítette: Farkas Tamás   •   v" + APP_VERSION, GOLD,
                new Font("Segoe UI", Font.BOLD, 12)), BorderLayout.WEST);
        JPanel creditRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        creditRight.setOpaque(false);
        NeonButton about = new NeonButton("NÉVJEGY", false);
        about.setPreferredSize(new Dimension(102, 31));
        about.addActionListener(e -> showAbout());
        creditRight.add(label("JAVA  /  LARAVEL  /  MYSQL", MUTED,
                new Font("Consolas", Font.PLAIN, 11)));
        creditRight.add(about);
        credit.add(creditRight, BorderLayout.EAST);
        content.add(credit, BorderLayout.SOUTH);

        new javax.swing.Timer(1000, e -> refreshClock()).start();
        refreshClock();
        liveSearch.setRepeats(false);
        refreshAccess();
        loadGames(1);
    }

    private JPanel createSidebar() {
        RoundedPanel sidebar = new RoundedPanel(SIDEBAR);
        sidebar.setPreferredSize(new Dimension(245, 100));
        sidebar.setLayout(new BorderLayout(0, 12));
        sidebar.setBorder(new EmptyBorder(20, 12, 14, 12));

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

        JPanel footer = new JPanel();
        footer.setOpaque(false);
        footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
        footer.add(label("Készítette: Farkas Tamás", GOLD, new Font("Segoe UI", Font.BOLD, 11)));
        footer.add(Box.createVerticalStrut(5));
        footer.add(label("VERZIÓ  " + APP_VERSION, MUTED, new Font("Consolas", Font.BOLD, 11)));
        footer.add(Box.createVerticalStrut(4));
        footer.add(label("JAVA  /  REST API", MUTED, new Font("Consolas", Font.PLAIN, 10)));
        footer.add(Box.createVerticalStrut(9));
        JPanel links = new JPanel(new GridLayout(1, 2, 6, 0));
        links.setOpaque(false);
        links.setAlignmentX(Component.LEFT_ALIGNMENT);
        NeonButton helpSide = new NeonButton("SÚGÓ", false);
        helpSide.addActionListener(e -> showHelp());
        NeonButton aboutSide = new NeonButton("NÉVJEGY", false);
        aboutSide.addActionListener(e -> showAbout());
        links.add(helpSide); links.add(aboutSide);
        footer.add(links);
        sidebar.add(footer, BorderLayout.SOUTH);
        return sidebar;
    }

    private void sidebarHeading(JPanel list, String title) {
        JLabel heading = label(title, MUTED, new Font("Segoe UI", Font.BOLD, 11));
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
            nav(sidebarOptions, "help", "Súgó / használati útmutató", "help", this::showHelp, false);
            nav(sidebarOptions, "logout", "Kijelentkezés", "logout", this::logout, false);

            nav(adminTopMenu, "games", "JÁTÉKOK", "games", this::openCatalog, true);
            nav(adminTopMenu, "new", "ÚJ JÁTÉK", "plus", this::showNewGame, true);
            nav(adminTopMenu, "reservations", "FOGLALÁSOK", "calendar", this::showAdminReservations, true);
            nav(adminTopMenu, "loans", "KÖLCSÖNZÉSEK", "loan", this::showAdminLoans, true);
            nav(adminTopMenu, "users", "JÁTÉKOSOK", "users", this::showUsers, true);
            nav(adminTopMenu, "messages", "ÜZENETEK", "mail", this::showAdminMessages, true);
            nav(adminTopMenu, "site", "WEBOLDAL", "globe", this::showSiteVisibility, true);
            nav(adminTopMenu, "timezone", "IDŐZÓNA", "timezone", this::showTimezoneSettings, true);
            nav(adminTopMenu, "help", "SÚGÓ", "help", this::showHelp, true);
        } else {
            sidebarHeading(sidebarOptions, "JÁTÉKTÉR");
            nav(sidebarOptions, "games", "Játékkatalógus", "games", this::openCatalog, false);
            if (player) {
                nav(sidebarOptions, "myreservations", "Saját foglalások", "calendar", this::showMyReservations, false);
                nav(sidebarOptions, "myloans", "Saját kölcsönzések", "loan", this::showMyLoans, false);
                sidebarHeading(sidebarOptions, "FIÓK");
                nav(sidebarOptions, "logout", "Kijelentkezés", "logout", this::logout, false);
            } else {
                nav(sidebarOptions, "login", "Játékos belépés", "users", () -> login(false), false);
                nav(sidebarOptions, "adminlogin", "Admin belépés", "shield", () -> login(true), false);
            }
            sidebarHeading(sidebarOptions, "BEÁLLÍTÁSOK");
            nav(sidebarOptions, "settings", "Szerverkapcsolat", "settings", this::showConnectionSettings, false);
            nav(sidebarOptions, "help", "Súgó / útmutató", "help", this::showHelp, false);
        }
        if (topBarScroll != null) topBarScroll.setVisible(admin);
        sidebarOptions.revalidate(); sidebarOptions.repaint();
        adminTopMenu.revalidate(); adminTopMenu.repaint();
        markNav(activeMenuKey);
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
        panel.setBorder(new EmptyBorder(19, 22, 15, 22));
        panel.setLayout(new BorderLayout(0, 13));

        JPanel top = new JPanel(new BorderLayout(10, 9));
        top.setOpaque(false);
        JPanel titleLine = new JPanel(new BorderLayout());
        titleLine.setOpaque(false);
        titleLine.add(label("JÁTÉKARCHÍVUM", WHITE, new Font("Segoe UI", Font.BOLD, 22)), BorderLayout.WEST);
        titleLine.add(itemCount, BorderLayout.EAST);
        top.add(titleLine, BorderLayout.NORTH);

        JPanel toolbar = new JPanel(new BorderLayout(9, 0));
        toolbar.setOpaque(false);
        search.setToolTipText("Gyorskereső: gépelés közben automatikusan keresünk, pl. Max Payne");
        search.getDocument().addDocumentListener(new DocumentListener() {
            private void changed() { liveSearch.restart(); }
            @Override public void insertUpdate(DocumentEvent e) { changed(); }
            @Override public void removeUpdate(DocumentEvent e) { changed(); }
            @Override public void changedUpdate(DocumentEvent e) { changed(); }
        });
        search.addActionListener(e -> { liveSearch.stop(); loadGames(1); });
        JLabel searchHint = label("⌕  GYORSKERESŐ", GREEN, new Font("Segoe UI", Font.BOLD, 12));
        searchHint.setBorder(new EmptyBorder(0, 0, 0, 7));
        toolbar.add(searchHint, BorderLayout.WEST);
        toolbar.add(search, BorderLayout.CENTER);
        JPanel findActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        findActions.setOpaque(false);
        NeonButton find = new NeonButton("⌕  KERESÉS", true);
        NeonButton refresh = new NeonButton("FRISSÍTÉS", false);
        NeonButton clear = new NeonButton("KERESÉS TÖRLÉSE", false);
        find.addActionListener(e -> loadGames(1));
        refresh.addActionListener(e -> loadGames(currentPage));
        clear.addActionListener(e -> clearCatalogFilters());
        findActions.add(find);
        findActions.add(clear);
        findActions.add(refresh);
        toolbar.add(findActions, BorderLayout.EAST);
        top.add(toolbar, BorderLayout.CENTER);

        // Teljes adatbázist átfogó, külön-külön és együtt is használható szűrők.
        JPanel advanced = new JPanel(new BorderLayout(0, 7));
        advanced.setOpaque(false);
        advanced.add(label("RÉSZLETES SZŰRÉS  •  A teljes adatbázisban  •  Kattints egy oszlopfejlécre a rendezéshez",
                MUTED, new Font("Segoe UI", Font.BOLD, 11)), BorderLayout.NORTH);
        JPanel filterGrid = new JPanel(new GridLayout(1, 6, 9, 0));
        filterGrid.setOpaque(false);
        catalogGenre.setToolTipText("Műfaj részlete alapján keres: például Akció, RPG");
        catalogPlatform.setToolTipText("Platform részlete alapján keres: például PC, Win98");
        catalogPublisher.setToolTipText("Kiadó alapján keres: például Electronic Arts");
        catalogYear.setToolTipText("Pontos megjelenési év (négy számjegy)");
        catalogStatus.setToolTipText("A tényleges készletállapot szerint szűr");
        catalogStatus.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        catalogStatus.setForeground(WHITE);
        catalogStatus.setBackground(FIELD);
        filterGrid.add(catalogFilterCell("MŰFAJ", catalogGenre));
        filterGrid.add(catalogFilterCell("PLATFORM", catalogPlatform));
        filterGrid.add(catalogFilterCell("KIADÓ", catalogPublisher));
        filterGrid.add(catalogFilterCell("MEGJELENÉS ÉVE", catalogYear));
        filterGrid.add(catalogFilterCell("ÁLLAPOT", catalogStatus));
        JPanel resetCell = new JPanel(new BorderLayout(0, 4)); resetCell.setOpaque(false);
        resetCell.add(label("SZŰRŐK", MUTED, new Font("Segoe UI", Font.BOLD, 11)), BorderLayout.NORTH);
        NeonButton resetFilters = new NeonButton("ÖSSZES TÖRLÉSE", false);
        resetFilters.addActionListener(e -> clearCatalogFilters());
        resetCell.add(resetFilters, BorderLayout.CENTER);
        filterGrid.add(resetCell);
        advanced.add(filterGrid, BorderLayout.CENTER);
        top.add(advanced, BorderLayout.SOUTH);
        watchCatalogFilter(catalogGenre);
        watchCatalogFilter(catalogPlatform);
        watchCatalogFilter(catalogPublisher);
        watchCatalogFilter(catalogYear);
        catalogYear.addActionListener(e -> loadGames(1));
        catalogStatus.addActionListener(e -> { if (!catalogFiltersResetting) liveSearch.restart(); });
        JPanel catalogHeader = new JPanel(new BorderLayout(0, 12));
        catalogHeader.setOpaque(false);
        catalogHeader.add(top, BorderLayout.NORTH);
        adminQuickActions.setOpaque(false);
        catalogEdit.addActionListener(e -> editGame());
        catalogActive.addActionListener(e -> toggleGameActive());
        catalogNew.addActionListener(e -> showNewGame());
        catalogWithdraw.addActionListener(e -> withdrawSelectedGame());
        catalogDelete.addActionListener(e -> deleteSelectedGamePermanently());
        catalogRefresh.addActionListener(e -> loadGames(currentPage));
        adminQuickActions.add(catalogEdit);
        adminQuickActions.add(catalogActive);
        adminQuickActions.add(catalogNew);
        adminQuickActions.add(catalogWithdraw);
        adminQuickActions.add(catalogDelete);
        adminQuickActions.add(catalogRefresh);
        JPanel adminQuickBlock = new JPanel(new BorderLayout(0, 8));
        adminQuickBlock.setOpaque(false);
        adminQuickBlock.add(label("JÁTÉK KEZELÉSE  •  Válassz egy sort a táblázatból", GREEN,
                new Font("Segoe UI", Font.BOLD, 12)), BorderLayout.NORTH);
        adminQuickBlock.add(adminQuickActions, BorderLayout.CENTER);
        adminQuickBlock.setBorder(new EmptyBorder(1, 0, 0, 0));
        catalogHeader.add(adminQuickBlock, BorderLayout.SOUTH);
        adminQuickBlock.setName("adminQuickBlock");
        adminQuickActions.setName("adminQuickActions");
        this.adminQuickBlock = adminQuickBlock;
        panel.add(catalogHeader, BorderLayout.NORTH);

        table.setFont(UI_FONT);
        table.setRowHeight(38);
        table.setForeground(WHITE);
        table.setBackground(FIELD);
        table.setGridColor(new Color(27, 68, 71));
        table.setShowVerticalLines(false);
        table.setSelectionBackground(new Color(19, 122, 99));
        table.setSelectionForeground(WHITE);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setPreferredSize(new Dimension(10, 40));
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
        table.getColumnModel().getColumn(5).setPreferredWidth(115);
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if ("admin".equals(role)) {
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

        JPanel footer = new JPanel(new BorderLayout(4, 9));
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
        footer.add(status, BorderLayout.SOUTH);
        panel.add(footer, BorderLayout.SOUTH);
        return panel;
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
        openGameButton.setText(admin ? "✎  JÁTÉK SZERKESZTÉSE" : "▤  JÁTÉK ADATLAPJA");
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
        String year = catalogYear.getText().trim();
        if (!year.isEmpty()) {
            if (!year.matches("\\d{4}")) {
                status.setText("Add meg az évet négy számjeggyel, például 1998.");
                return;
            }
            int yearNumber = Integer.parseInt(year);
            if (yearNumber < 1970 || yearNumber > 2100) {
                status.setText("A kereshető év 1970 és 2100 közé essen.");
                return;
            }
        }
        String base = "admin".equals(role) ? "/admin/games" : "/games";
        StringBuilder path = new StringBuilder(base)
            .append("?page=").append(page).append("&per_page=20")
            .append("&search=").append(URLEncoder.encode(search.getText().trim(), StandardCharsets.UTF_8))
            .append("&genre=").append(URLEncoder.encode(catalogGenre.getText().trim(), StandardCharsets.UTF_8))
            .append("&platform=").append(URLEncoder.encode(catalogPlatform.getText().trim(), StandardCharsets.UTF_8))
            .append("&publisher=").append(URLEncoder.encode(catalogPublisher.getText().trim(), StandardCharsets.UTF_8))
            .append("&year=").append(URLEncoder.encode(year, StandardCharsets.UTF_8))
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
                    str(g.get("platform")), str(g.get("release_year")), str(g.get("availability_text"))});
            }
            if (!rows.isEmpty()) table.setRowSelectionInterval(0, 0);
            updateCatalogActions();
            currentPage = integer(data.get("current_page"), 1);
            lastPage = integer(data.get("last_page"), 1);
            pageInfo.setText(currentPage + " / " + lastPage);
            itemCount.setText(str(data.get("total")) + " JÁTÉK");
            status.setText("✓ " + rows.size() + " játék ezen az oldalon  •  "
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
        fields.add(label("SZERVERKAPCSOLAT  /  LARAVEL REST API", GREEN, new Font("Segoe UI", Font.BOLD, 21)));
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

    private void login(boolean administrator) {
        if (token != null) { notifyUser("Előbb jelentkezz ki a jelenlegi fiókodból."); return; }
        JDialog dialog = dialog(administrator ? "ADMINISZTRÁTORI BELÉPÉS" : "JÁTÉKOS BELÉPÉS", 440, 375);
        JPanel area = formBody();
        area.add(label(administrator ? "RETRO CONTROL // JOGOSULTSÁG ELLENŐRZÉSE" : "JÁTÉKOSFIÓK // BELÉPÉS", GREEN, BOLD));
        area.add(Box.createVerticalStrut(20));
        JTextField email = input(25);
        JPasswordField pass = passwordInput();
        fieldRow(area, "E-MAIL-CÍM", email);
        fieldRow(area, "JELSZÓ", pass);
        JCheckBox reveal = new JCheckBox("Jelszó megjelenítése");
        reveal.setOpaque(false); reveal.setForeground(MUTED);
        char echo = pass.getEchoChar();
        reveal.addActionListener(e -> pass.setEchoChar(reveal.isSelected() ? (char) 0 : echo));
        area.add(reveal);
        area.add(Box.createVerticalStrut(22));
        NeonButton submit = new NeonButton(administrator ? "★  ADMIN BELÉPÉS" : "➜  BELÉPÉS", true);
        submit.setAlignmentX(Component.LEFT_ALIGNMENT);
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
                identity.setText((administrator ? "★ ADMIN: " : "◈ JÁTÉKOS: ") + str(user.get("name")));
                identity.setForeground(administrator ? GOLD : GREEN);
                dialog.dispose();
                refreshAccess();
                openCatalog();
                status.setText("✓ Sikeres " + (administrator ? "adminisztrátori" : "játékos") + " bejelentkezés");
                loadGames(1);
            }, () -> submit.setEnabled(true), cause -> {
                if (cause instanceof Api.RateLimitException limit) {
                    startLoginCooldown(submit, limit.seconds);
                }
            });
        });
        area.add(submit);
        dialog.setContentPane(wrapDialog(dialog, area));
        dialog.setVisible(true);
    }

    // A helyes jelszoval belepo jatekos nem zarhato ki a korabbi hibak miatt.
    // A backend csak a TOVABBI rossz jelszavas probalkozasokat varakoztatja.
    private void startLoginCooldown(NeonButton submit, int seconds) {
        submit.setEnabled(true);
        status.setText("⚠ Sok hibás jelszó. Helyes adatokkal azonnal beléphetsz; "
                + "újabb hibás próbához várj " + Math.max(1, seconds) + " másodpercet.");
    }

    private void logout() {
        if (token == null) return;
        String oldToken = token;
        String endpoint = "admin".equals(role) ? "/admin/logout" : "/logout";
        task("KIJELENTKEZÉS...", () -> api.request("POST", endpoint, "{}", oldToken), response -> {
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
        // Ha a Windows grafikus környezete támogatja, az ablak valóban kerek sarkú.
        // Nem támogatott gépen a belső felület ettől még lekerekített marad.
        try {
            d.setBackground(new Color(0, 0, 0, 0));
            d.setShape(new RoundRectangle2D.Double(0, 0, d.getWidth(), d.getHeight(), 30, 30));
        } catch (UnsupportedOperationException | IllegalComponentStateException ex) {
            d.getContentPane().setBackground(SIDEBAR);
        }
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
            showActionRows("JÁTÉKOSOK  /  ADMINISZTRÁCIÓ",
                    new String[]{"ID", "NÉV", "E-MAIL", "REGISZTRÁLT", "UTOLSÓ AKTIVITÁS", "LETILTVA"}, users,
                    new String[]{"id", "name", "email", "created_at", "last_seen_at", "is_suspended"},
                    "JÁTÉKOS KEZELÉSE", this::manageUser, null, null);
        });
    }

    private void manageUser(Map<String, Object> user) {
        if (!"admin".equals(role)) return;
        JDialog d=dialog("JÁTÉKOS KEZELÉSE",620,400);
        JPanel area = new JPanel(new BorderLayout(0, 14)); area.setOpaque(false);
        RoundedPanel header = new RoundedPanel(new Color(10, 39, 45), LINE, 22);
        header.setBorder(new EmptyBorder(15, 20, 15, 20));
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(label("JÁTÉKOS #" + str(user.get("id")), GOLD, BOLD));
        header.add(Box.createVerticalStrut(8));
        header.add(label(str(user.get("name")), GREEN, new Font("Segoe UI", Font.BOLD, 23)));
        header.add(Box.createVerticalStrut(6));
        header.add(label(str(user.get("email")), MUTED, UI_FONT));
        area.add(header, BorderLayout.NORTH);
        RoundedPanel buttons = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        buttons.setBorder(new EmptyBorder(12, 13, 12, 13));
        buttons.setLayout(new GridLayout(0, 1, 9, 9));
        boolean banned=Boolean.TRUE.equals(user.get("is_suspended"));
        NeonButton ban=new NeonButton(banned ? "✓  LETILTÁS FELOLDÁSA" : "⊘  JÁTÉKOS LETILTÁSA",true);
        ban.addActionListener(e->{
            d.dispose();
            if (!confirmAction("JÁTÉKOS JOGOSULTSÁG",banned ? "Feloldod a játékos tiltását?" : "Letiltod a játékos fiókját?"))return;
            String body="{\"is_suspended\":"+(!banned)+"}";
            task("JÁTÉKOS ÁLLAPOT...", ()->api.request("PATCH","/admin/users/"+user.get("id")+"/suspension",body,token),o->{
                notifyUser(banned?"A tiltás feloldva.":"A játékos letiltva.");showUsers();
            });
        });
        NeonButton send=new NeonButton("✉  ÜZENET KÜLDÉSE",false);
        send.addActionListener(e->{d.dispose();composeMessage(user);});
        NeonButton conversation=new NeonButton("▤  BESZÉLGETÉSI ELŐZMÉNY",false);
        conversation.addActionListener(e->{d.dispose();showUserMessages(user);});
        NeonButton delete=new NeonButton("×  JÁTÉKOS TÖRLÉSE",false);
        delete.addActionListener(e->{d.dispose();
            if (!confirmAction("FIÓK TÖRLÉSE", "Törlöd a játékost?\nElőzmény esetén a szerver nem engedi."))return;
            task("FIÓK TÖRLÉSE...",()->api.request("DELETE","/admin/users/"+user.get("id"),"{}",token),o->{
                notifyUser("Játékos törölve.");showUsers();
            });
        });
        for(NeonButton b:new NeonButton[]{ban,send,conversation,delete})buttons.add(b);
        area.add(buttons,BorderLayout.CENTER);
        d.setContentPane(wrapDialog(d, area));d.setVisible(true);
    }

    private void composeMessage(Map<String, Object> user) {
        String message=askText("ÜZENET KÜLDÉSE", "Üzenet: "+str(user.get("name")));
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

        inboxTable.setFont(UI_FONT); inboxTable.setRowHeight(54);
        inboxTable.setBackground(FIELD); inboxTable.setForeground(WHITE);
        inboxTable.setSelectionBackground(new Color(20, 105, 90));
        inboxTable.setSelectionForeground(WHITE); inboxTable.setGridColor(LINE);
        inboxTable.setShowVerticalLines(false); inboxTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        styleTableHeader(inboxTable);
        inboxTable.getColumnModel().getColumn(0).setPreferredWidth(35);
        inboxTable.getColumnModel().getColumn(0).setMaxWidth(43);
        inboxTable.getColumnModel().getColumn(1).setPreferredWidth(155);
        inboxTable.getColumnModel().getColumn(2).setPreferredWidth(85);
        inboxTable.getColumnModel().getColumn(3).setPreferredWidth(120);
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
        bottom.add(label("● Új üzenet     ✓ Olvasott", MUTED, UI_FONT));
        panel.add(bottom, BorderLayout.SOUTH);
        clearInboxSelection();
        return panel;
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
            for (Map<String, Object> msg : inboxRows) {
                inboxModel.addRow(new Object[]{
                    msg.get("admin_read_at") == null ? "●" : "✓",
                    str(msg.get("player_name")),
                    "admin".equals(msg.get("sender_role")) ? "ADMIN →" : "← JÁTÉKOS",
                    friendlyTableValue("created_at", msg.get("created_at"))
                });
            }
            filterInbox();
            if (inboxTable.getRowCount() > 0) inboxTable.setRowSelectionInterval(0, 0);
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
        if (msg.get("admin_read_at") == null && markingRead.add(id)) {
            task("ÜZENET OLVASOTTNAK JELÖLÉSE...",
                    () -> api.request("PATCH", "/admin/messages/" + id + "/read", "{}", token), response -> {
                        markingRead.remove(id);
                        msg.put("admin_read_at", "olvasva");
                        int index = inboxRows.indexOf(msg);
                        if (index >= 0) inboxModel.setValueAt("✓", index, 0);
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

    private static JPanel searchToolbar(JTable grid, DefaultTableModel model, int originalCount,
                                        String hint) {
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        grid.setRowSorter(sorter);
        JPanel toolbar = new JPanel(new BorderLayout(11, 6));
        toolbar.setOpaque(false);
        RoundedPanel inputPanel = new RoundedPanel(new Color(9, 31, 38), LINE, 18);
        inputPanel.setLayout(new BorderLayout(8, 0));
        inputPanel.setBorder(new EmptyBorder(7, 13, 7, 12));
        JLabel title = label("GYORSKERESŐ", GREEN, new Font("Segoe UI", Font.BOLD, 12));
        JTextField query = input(20);
        query.setToolTipText(hint + " – gépelésre automatikusan szűrünk");
        query.setPreferredSize(new Dimension(100, 37));
        inputPanel.add(title, BorderLayout.WEST);
        inputPanel.add(query, BorderLayout.CENTER);
        toolbar.add(inputPanel, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 4)); buttons.setOpaque(false);
        JLabel resultCount = label(originalCount + " / " + originalCount + " találat", MUTED, UI_FONT);
        NeonButton find = new NeonButton("KERESÉS", true);
        NeonButton reset = new NeonButton("ÖSSZES", false);
        Runnable apply = () -> {
            String needle = normalizedSearch(query.getText());
            if (needle.isEmpty()) sorter.setRowFilter(null);
            else sorter.setRowFilter(new RowFilter<DefaultTableModel, Integer>() {
                @Override public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> entry) {
                    for (int i = 0; i < entry.getValueCount(); i++) {
                        Object value = entry.getValue(i);
                        if (value != null && normalizedSearch(String.valueOf(value)).contains(needle)) return true;
                    }
                    return false;
                }
            });
            resultCount.setText(grid.getRowCount() + " / " + originalCount + " találat");
        };
        javax.swing.Timer debounce = new javax.swing.Timer(250, e -> apply.run());
        debounce.setRepeats(false);
        query.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { debounce.restart(); }
            @Override public void removeUpdate(DocumentEvent e) { debounce.restart(); }
            @Override public void changedUpdate(DocumentEvent e) { debounce.restart(); }
        });
        query.addActionListener(e -> { debounce.stop(); apply.run(); });
        find.addActionListener(e -> { debounce.stop(); apply.run(); });
        reset.addActionListener(e -> { debounce.stop(); query.setText(""); apply.run(); });
        buttons.add(resultCount); buttons.add(find); buttons.add(reset);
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
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (Map<String,Object> item : data) {
            Object[] values = new Object[keys.length];
            for (int i = 0; i < keys.length; i++) values[i] = friendlyTableValue(keys[i], item.get(keys[i]));
            model.addRow(values);
        }
        JTable grid = modernTable(model);
        head.add(searchToolbar(grid, model, data.size(), subtitle), BorderLayout.SOUTH);
        area.add(head, BorderLayout.NORTH);
        JScrollPane scroll = styledScroll(grid);
        area.add(tableCard(scroll), BorderLayout.CENTER);
        JPanel actions = actionCard();
        if (first != null) {
            NeonButton button = new NeonButton(firstText, true);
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
            NeonButton button = new NeonButton(secondText, false);
            button.addActionListener(e -> {
                int index = grid.getSelectedRow();
                if (index < 0) { notifyUser("Előbb jelölj ki egy sort a táblázatból."); return; }
                Map<String,Object> row = data.get(grid.convertRowIndexToModel(index));
                if (!embedded) d.dispose();
                second.accept(row);
            });
            actions.add(button);
        }
        NeonButton close = new NeonButton("JÁTÉKARCHÍVUM", false);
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

    /** Beépített útmutató; adminnak a középső munkaterületen, játékosnak ablakban. */
    private void showHelp() {
        JPanel page = new JPanel(new BorderLayout(0, 15)); page.setOpaque(false);
        JPanel top = new JPanel(new BorderLayout(0, 7)); top.setOpaque(false);
        top.add(label("SÚGÓ  /  A PROGRAM HASZNÁLATA", GREEN,
                new Font("Segoe UI", Font.BOLD, 23)), BorderLayout.NORTH);
        top.add(label("Válassz témát, és kövesd a rövid, számozott lépéseket.", MUTED, UI_FONT),
                BorderLayout.SOUTH);
        page.add(top, BorderLayout.NORTH);
        JPanel sections = new JPanel(); sections.setOpaque(false);
        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        addHelpSection(sections, "01   JÁTÉKARCHÍVUM ÉS KERESÉS",
            "A Gyorskereső a címben keres. A Műfaj, Platform, Kiadó, Év és Állapot szűrő kombinálható.\n"
          + "Az oszlopfejlécre kattintva növekvő vagy csökkenő rendezést állíthatsz be.\n"
          + "A játékoknál a keresés és a rendezés az egész adatbázisra vonatkozik, nem csak a jelenlegi oldalra.\n"
          + "Jelölj ki egy sort: Szerkesztés, Inaktiválás, Kivonás vagy Végleges törlés.");
        addHelpSection(sections, "02   FOGLALÁSOK / JÁTÉK ÁTADÁSA",
            "A játékos a weben foglal. Itt válaszd ki a 'Függőben' foglalást, majd az Átvétel rögzítése gombot.\n"
          + "A művelet aktív kölcsönzést hoz létre. A lemondott vagy lejárt foglalás nem adható át.");
        addHelpSection(sections, "03   KÖLCSÖNZÉSEK / VISSZAHOZÁS",
            "A Gyorskeresőben játékcím, játékos, azonosító vagy dátum alapján kereshetsz.\n"
          + "Jelöld ki a nyitott kölcsönzést, majd válaszd a Visszahozás rögzítése gombot.");
        addHelpSection(sections, "04   JÁTÉKOSOK KEZELÉSE",
            "Név vagy e-mail alapján szűrj a Gyorskeresőben. A Játékos kezelése gombbal\n"
          + "tiltást kezelhetsz, üzenetet küldhetsz, megnézheted az előzményeket, illetve törölhetsz fiókot.");
        addHelpSection(sections, "05   ÜZENETEK / POSTALÁDA",
            "Válaszd ki a játékos üzenetét bal oldalon. Jobbra olvashatod az üzenetet és írhatod meg a választ.\n"
          + "Az Archiválás nem törli végleg az üzenetet. Az Archivált üzenetek kapcsolóval visszakereshető.");
        addHelpSection(sections, "06   WEBOLDAL ÉS API-BEÁLLÍTÁSOK",
            "A Weboldal állapota menüben engedélyezheted vagy letilthatod a nyilvános foglalást.\n"
          + "A Szerver beállítása menüben tesztelheted az API-t; új címet kijelentkezve menthetsz.");
        addHelpSection(sections, "07   ADMIN IDŐZÓNA",
            "Az admin a bal oldali Rendszer / Időzóna menüben állítja be a megjelenítés időzónáját.\n"
          + "Az óra és a listák időpontjai az új zónában látszanak. A szerver és a kölcsönzési határidők változatlanok.");
        addHelpSection(sections, "08   TUDNIVALÓK ÉS BIZTONSÁG",
            "Az inaktiválás nem töröl adatot. A végleges törlés visszafordíthatatlan lehet.\n"
          + "A keresés a játékos- és kölcsönzéslistán a backendből betöltött legfeljebb 100 rekord között működik.");
        JScrollPane scroll = styledScroll(sections);
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        page.add(scroll, BorderLayout.CENTER);
        if ("admin".equals(role)) showAdminView("help", page);
        else {
            JDialog d = dialog("RETRO CONTROL  /  SÚGÓ", 850, 680);
            d.setContentPane(wrapDialog(d, page)); d.setVisible(true);
        }
    }

    private static void addHelpSection(JPanel list, String title, String description) {
        RoundedPanel card = new RoundedPanel(new Color(9, 32, 39), LINE, 20);
        card.setLayout(new BorderLayout(0, 7));
        card.setBorder(new EmptyBorder(13, 17, 14, 17));
        JLabel heading = label(title, GREEN, new Font("Segoe UI", Font.BOLD, 14));
        card.add(heading, BorderLayout.NORTH);
        JTextArea body = textArea(3);
        body.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        body.setText(description); body.setEditable(false); body.setFocusable(false);
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(0, 0, 0, 0));
        card.add(body, BorderLayout.CENTER);
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 115));
        card.setPreferredSize(new Dimension(550, 108));
        list.add(card); list.add(Box.createVerticalStrut(10));
    }

    /** Kattintható lábléc + felugró névjegy a vizsgabemutatóhoz. */
    private void showAbout() {
        JDialog d = dialog("RETRO CONTROL  /  NÉVJEGY", 640, 560);
        JPanel page = new JPanel(new BorderLayout(0, 14)); page.setOpaque(false);
        RoundedPanel card = new RoundedPanel(new Color(9, 31, 38), LINE, 22);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(23, 26, 23, 26));
        JLabel title = label("RETRO JÁTÉK KÖLCSÖNZŐ", GREEN, new Font("Segoe UI", Font.BOLD, 25));
        title.setAlignmentX(Component.LEFT_ALIGNMENT); card.add(title);
        card.add(Box.createVerticalStrut(8));
        JLabel version = label("Retro Control – verzió " + APP_VERSION, GOLD, BOLD);
        version.setAlignmentX(Component.LEFT_ALIGNMENT); card.add(version);
        card.add(Box.createVerticalStrut(21));
        JLabel author = label("Készítette: Farkas Tamás", WHITE, new Font("Segoe UI", Font.BOLD, 19));
        author.setAlignmentX(Component.LEFT_ALIGNMENT); card.add(author);
        card.add(Box.createVerticalStrut(15));
        for (String item : new String[]{
            "Asztali kliens: Java 17+ / Swing",
            "Backend: PHP / Laravel REST API",
            "Adatbázis: MySQL",
            "Hitelesítés: Laravel Sanctum",
            "Kommunikáció: HTTP(S) / JSON",
            "Felhasználói felület: saját Retro Control dizájn"
        }) {
            JLabel line = label("•  " + item, MUTED, UI_FONT);
            line.setAlignmentX(Component.LEFT_ALIGNMENT); card.add(line);
            card.add(Box.createVerticalStrut(7));
        }
        card.add(Box.createVerticalStrut(8));
        JLabel credits = label("Szoftverfejlesztő és -tesztelő vizsgaremek", GOLD, UI_FONT);
        credits.setAlignmentX(Component.LEFT_ALIGNMENT); card.add(credits);
        page.add(card, BorderLayout.CENTER);
        JPanel actions = actionCard();
        NeonButton close = new NeonButton("BEZÁRÁS", true);
        close.addActionListener(e -> d.dispose()); actions.add(close);
        page.add(actions, BorderLayout.SOUTH);
        d.setContentPane(wrapDialog(d, page)); d.setVisible(true);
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
        card.setBorder(new EmptyBorder(11, 11, 12, 11));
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
        copy.add(label(title, GREEN, new Font("Segoe UI", Font.BOLD, 21)));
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
        panel.setLayout(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        panel.setBorder(new EmptyBorder(2, 10, 2, 10));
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
                    component.setForeground(WHITE);
                }
                if (component instanceof JComponent cell) {
                    cell.setBorder(new EmptyBorder(0, 13, 0, 10));
                    Object value = getValueAt(row, col);
                    cell.setToolTipText(value == null ? null : value.toString());
                }
                return component;
            }
        };
        grid.setFont(UI_FONT);
        grid.setRowHeight(43);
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
        return grid;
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

    private static JLabel label(String text, Color color, Font font) {
        JLabel result = new JLabel(text); result.setForeground(color); result.setFont(font); return result;
    }
    private static JTextField input(int cols) {
        JTextField field = new JTextField(cols);
        field.setFont(UI_FONT); field.setForeground(WHITE); field.setCaretColor(GREEN);
        field.setBackground(FIELD);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), new EmptyBorder(10, 11, 10, 11)));
        return field;
    }
    private static JPasswordField passwordInput() {
        JPasswordField f = new JPasswordField(25); f.setFont(UI_FONT);
        f.setForeground(WHITE); f.setCaretColor(GREEN); f.setBackground(FIELD);
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), new EmptyBorder(9, 11, 9, 11)));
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
        d.setIconImages(brandIcons());
        d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        d.setSize(width, height); d.setLocationRelativeTo(this);
        // Ha az operációs rendszer támogatja, a teljes ablak sarka is lekerekített.
        try {
            GraphicsDevice device = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
            if (device.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)) {
                d.setShape(new RoundRectangle2D.Double(0, 0, width, height, 27, 27));
                d.addComponentListener(new ComponentAdapter() {
                    @Override public void componentResized(ComponentEvent e) {
                        d.setShape(new RoundRectangle2D.Double(0, 0, d.getWidth(), d.getHeight(), 27, 27));
                    }
                });
            }
        } catch (UnsupportedOperationException | SecurityException ignored) {
            // Távoli asztalon és néhány Linux rendszerben téglalap marad, a belső kártyák kerekek.
        }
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
        header.add(label(window.getTitle(), GREEN, new Font("Segoe UI", Font.BOLD, 14)), BorderLayout.CENTER);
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
        wrapper.add(header, BorderLayout.NORTH);
        wrapper.add(child, BorderLayout.CENTER);
        return wrapper;
    }

    private static final class RoundedPanel extends JPanel {
        private final Color fill;
        private final Color stroke;
        private final int radius;
        RoundedPanel(Color fill) { this(fill, LINE, 24); }
        RoundedPanel(Color fill, Color stroke, int radius) {
            this.fill = fill;
            this.stroke = stroke;
            this.radius = radius;
            setOpaque(false);
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = Math.max(0, getWidth() - 4);
            int h = Math.max(0, getHeight() - 5);
            d.setColor(new Color(0, 0, 0, 70));
            d.fillRoundRect(3, 4, Math.max(0, w - 1), Math.max(0, h - 1), radius, radius);
            d.setColor(fill);
            d.fillRoundRect(1, 1, w, h, radius, radius);
            d.setColor(stroke);
            d.setStroke(new BasicStroke(1f));
            d.drawRoundRect(1, 1, w, h, radius, radius);
            d.dispose();
        }
    }

    /** Saját vektoros piktogramok: platformfüggetlenek, egységes méretűek. */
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
            g.setColor(c instanceof AbstractButton b && b.isSelected() ? BG : GREEN);
            switch (type) {
                case "games" -> { g.drawRoundRect(2, 5, 15, 10, 4, 4); g.drawLine(5, 9, 9, 9); g.drawLine(7, 7, 7, 11); g.fillOval(12, 7, 3, 3); }
                case "plus" -> { g.drawRoundRect(2, 2, 15, 15, 3, 3); g.drawLine(9, 5, 9, 14); g.drawLine(5, 9, 14, 9); }
                case "calendar" -> { g.drawRoundRect(2, 4, 15, 13, 2, 2); g.drawLine(2, 8, 17, 8); g.drawLine(6, 2, 6, 6); g.drawLine(13, 2, 13, 6); g.fillOval(6, 11, 3, 3); }
                case "loan" -> { g.drawRoundRect(2, 3, 15, 13, 3, 3); g.drawLine(5, 8, 14, 8); g.drawLine(5, 12, 12, 12); }
                case "users" -> { g.drawOval(6, 2, 7, 7); g.drawArc(2, 9, 15, 12, 0, 180); }
                case "mail" -> { g.drawRoundRect(1, 4, 17, 12, 2, 2); g.drawLine(2, 5, 9, 11); g.drawLine(9, 11, 17, 5); }
                case "globe" -> { g.drawOval(2, 2, 15, 15); g.drawOval(6, 2, 7, 15); g.drawLine(2, 9, 17, 9); }
                case "settings" -> { g.drawOval(3, 3, 13, 13); g.drawOval(7, 7, 5, 5); g.drawLine(9, 0, 9, 3); g.drawLine(9, 16, 9, 19); }
                case "timezone" -> { g.drawOval(2, 2, 15, 15); g.drawLine(9, 4, 9, 9); g.drawLine(9, 9, 14, 11); g.fillOval(8, 8, 3, 3); }
                case "help" -> { g.drawRoundRect(2, 3, 15, 14, 3, 3); g.drawArc(6, 5, 7, 6, 0, 170); g.drawLine(9, 11, 9, 12); g.fillOval(8, 14, 2, 2); }
                case "logout" -> { g.drawRoundRect(2, 3, 10, 13, 2, 2); g.drawLine(9, 9, 18, 9); g.drawLine(15, 6, 18, 9); g.drawLine(15, 12, 18, 9); }
                case "shield" -> { g.drawPolygon(new int[]{9,16,16,9,2}, new int[]{1,4,10,17,10}, 5); g.drawLine(6, 9, 8, 11); g.drawLine(8, 11, 13, 6); }
                default -> { g.drawRoundRect(2, 2, 15, 15, 3, 3); }
            }
            g.dispose();
        }
    }

    private static final class NavButton extends JButton {
        private boolean hovered;
        private final boolean top;
        NavButton(String text, String symbol, boolean top) {
            super(text, new MenuIcon(symbol));
            this.top = top;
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
            g.setColor(isSelected() ? GREEN : hovered ? new Color(25, 74, 73) : new Color(13, 46, 53));
            g.fillRoundRect(1, 1, getWidth()-3, getHeight()-3, 11, 11);
            if (isSelected()) { g.setColor(new Color(5, 78, 62)); g.drawRoundRect(1, 1, getWidth()-3, getHeight()-3, 11, 11); }
            g.dispose();
            setForeground(isSelected() ? BG : WHITE);
            super.paintComponent(graphics);
        }
    }

    private static final class NeonButton extends JButton {
        private final boolean primary;
        private boolean hover;
        private boolean danger;
        NeonButton dangerStyle() { danger = true; repaint(); return this; }
        NeonButton(String text, boolean primary) {
            super(text); this.primary = primary;
            setForeground(primary ? BG : WHITE);
            setFont(new Font("Segoe UI", Font.BOLD, 12));
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(10, 16, 10, 16));
            setPreferredSize(new Dimension(Math.max(100, getFontMetrics(getFont()).stringWidth(text)+40), 40));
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
                    primary ? (hover ? new Color(129, 255, 210) : GREEN) :
                    (hover ? new Color(32, 105, 95) : new Color(18, 61, 66));
            d.setColor(new Color(0, 0, 0, 70));
            d.fillRoundRect(1, 4, getWidth()-2, getHeight()-5, 13, 13);
            d.setColor(fill); d.fillRoundRect(1, 1, getWidth()-2, getHeight()-5, 12, 12);
            d.setColor(enabled ? (danger ? new Color(236, 98, 108) : primary ? GREEN : LINE) : new Color(40, 69, 71));
            d.setStroke(new BasicStroke(1f));
            d.drawRoundRect(1, 1, getWidth()-2, getHeight()-5, 12, 12);
            d.dispose();
            setForeground(!enabled ? new Color(129, 153, 154) : danger ? WHITE : primary ? BG : WHITE);
            super.paintComponent(g);
        }
    }

    private final class Hero extends JPanel {
        private Image art;
        Hero() {
            setOpaque(false);
            setLayout(new BorderLayout());
            setPreferredSize(new Dimension(10, 132));
            setBorder(new EmptyBorder(21, 26, 18, 26));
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
            identity.setAlignmentX(Component.RIGHT_ALIGNMENT);
            right.add(prefix); right.add(Box.createVerticalStrut(10));
            right.add(clock); right.add(Box.createVerticalStrut(20)); right.add(identity);
            add(right, BorderLayout.EAST);
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape shape = new RoundRectangle2D.Double(0, 0, getWidth()-1, getHeight()-1, 25, 25);
            d.setClip(shape);
            d.setColor(new Color(10, 31, 36)); d.fill(shape);
            if (art != null) {
                double scale = Math.max((double) getWidth() / art.getWidth(null), (double) getHeight() / art.getHeight(null));
                int w = (int)(art.getWidth(null) * scale);
                int h = (int)(art.getHeight(null) * scale);
                d.drawImage(art, (getWidth()-w)/2, (getHeight()-h)/2, w, h, null);
            }
            d.setPaint(new GradientPaint(0, 0, new Color(4, 20, 26, 242), getWidth(), 0,
                    new Color(6, 26, 32, 178)));
            d.fillRect(0, 0, getWidth(), getHeight());
            d.setClip(null);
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
