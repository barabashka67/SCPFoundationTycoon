using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Media.Imaging;
using System.Windows.Shapes;
using Microsoft.Win32;
using ScpLauncher.Core;
using Path = System.IO.Path;

namespace ScpLauncher.App;

public partial class MainWindow : Window
{
    private readonly LauncherConfig cfg = LauncherConfig.Load();
    private readonly List<FrameworkElement> pages = new();
    private int current;
    private CancellationTokenSource? cts;
    private TextBlock? msState, nameText, statText;
    private Image? faceImg, skinBig;
    private bool building;

    private static readonly string[] NavNames = { "Главная", "Модули", "Скины", "Аккаунт", "Настройки", "О проекте" };

    public MainWindow()
    {
        InitializeComponent();
        ApplyTheme();
        Badge.Text = "●  MC " + Installer.McVersion + "  ·  Fabric  ·  v2.0.0";
        LogoMark.OpacityMask = new ImageBrush(new BitmapImage(new Uri("pack://application:,,,/Assets/logo.png")));
        BuildNav();
        BuildPages();
        Show(0, false);
        Loaded += (_, _) => FadeIn(this, 0.35);
    }

    // ---------- оформление ----------
    private void ApplyTheme()
    {
        var c = (Color)ColorConverter.ConvertFromString(cfg.AccentHex);
        Application.Current.Resources["AccentColor"] = c;
        Application.Current.Resources["AccentBrush"] = new SolidColorBrush(c);
    }

    private static void FadeIn(UIElement e, double sec)
    {
        e.Opacity = 0;
        e.BeginAnimation(OpacityProperty, new DoubleAnimation(0, 1, TimeSpan.FromSeconds(sec)) { EasingFunction = new CubicEase { EasingMode = EasingMode.EaseOut } });
    }

    private void Drag(object sender, MouseButtonEventArgs e) { if (e.ButtonState == MouseButtonState.Pressed) DragMove(); }
    private void OnMinimize(object sender, RoutedEventArgs e) => WindowState = WindowState.Minimized;
    private void OnClose(object sender, RoutedEventArgs e) => Close();

    // ---------- навигация ----------
    private void BuildNav()
    {
        Nav.Children.Clear();
        for (int i = 0; i < NavNames.Length; i++)
        {
            int idx = i;
            var rb = new RadioButton { Content = NavNames[i], GroupName = "nav", Style = (Style)FindResource("NavItem"), IsChecked = i == current };
            rb.Checked += (_, _) => { if (!building) Show(idx, true); };
            Nav.Children.Add(rb);
        }
    }

    private void Show(int idx, bool animate)
    {
        current = idx;
        for (int i = 0; i < pages.Count; i++) pages[i].Visibility = i == idx ? Visibility.Visible : Visibility.Collapsed;
        if (!animate || !cfg.Anim) return;
        var p = pages[idx];
        var tt = new TranslateTransform(0, 14); p.RenderTransform = tt;
        FadeIn(p, 0.28);
        tt.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(14, 0, TimeSpan.FromSeconds(0.28)) { EasingFunction = new CubicEase { EasingMode = EasingMode.EaseOut } });
    }

    private void BuildPages()
    {
        building = true;
        Pages.Children.Clear(); pages.Clear();
        pages.Add(PageHome()); pages.Add(PageModules()); pages.Add(PageSkins()); pages.Add(PageAccount()); pages.Add(PageSettings()); pages.Add(PageAbout());
        foreach (var p in pages) Pages.Children.Add(p);
        building = false;
        Show(current, false);
    }

    // ---------- помощники UI ----------
    private Style S(string key) => (Style)FindResource(key);
    private TextBlock T(string text, string style = "", double mb = 0) { var t = new TextBlock { Text = text, Margin = new Thickness(0, 0, 0, mb) }; if (style != "") t.Style = S(style); return t; }
    private Border Card(UIElement child, double pad = 18) => new() { Style = S("Card"), Child = child, Padding = new Thickness(pad, pad - 2, pad, pad - 2), Margin = new Thickness(0, 0, 12, 12) };
    private Button Btn(string text, Action a) { var b = new Button { Content = text, Style = S("GlowButton") }; b.Click += (_, _) => a(); return b; }

    private ToggleButton Sw(bool on, Action<bool> set)
    {
        var t = new ToggleButton { Style = S("Switch"), IsChecked = on, VerticalAlignment = VerticalAlignment.Top };
        t.Checked += (_, _) => set(true); t.Unchecked += (_, _) => set(false); return t;
    }

    private FrameworkElement Sl(int min, int max, int val, string unit, Action<int> set)
    {
        var g = new Grid { Margin = new Thickness(0, 8, 0, 0) };
        g.ColumnDefinitions.Add(new ColumnDefinition()); g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var lab = new TextBlock { Text = val + unit, Width = 70, TextAlignment = TextAlignment.Right, Foreground = Brushes.White, VerticalAlignment = VerticalAlignment.Center };
        var s = new Slider { Minimum = min, Maximum = max, Value = val, Style = S("Rail"), IsMoveToPointEnabled = true };
        s.ValueChanged += (_, e) => { int v = (int)Math.Round(e.NewValue); lab.Text = v + unit; set(v); };
        Grid.SetColumn(lab, 1); g.Children.Add(s); g.Children.Add(lab); return g;
    }

    private static int groupId;
    private FrameworkElement Chips(string[] opts, string cur, Action<string> set)
    {
        var w = new WrapPanel { Margin = new Thickness(0, 8, 0, 0) }; string grp = "g" + groupId++;
        foreach (var o in opts)
        {
            var rb = new RadioButton { Content = o, GroupName = grp, Style = S("Chip"), IsChecked = o == cur };
            rb.Checked += (_, _) => set(o); w.Children.Add(rb);
        }
        return w;
    }

    private Border Module(string title, string desc, FrameworkElement? below = null, FrameworkElement? right = null)
    {
        var sp = new StackPanel();
        var top = new Grid(); top.ColumnDefinitions.Add(new ColumnDefinition()); top.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var tv = new StackPanel(); tv.Children.Add(T(title, "CardTitle")); tv.Children.Add(T(desc, "Muted"));
        ((TextBlock)tv.Children[1]).Margin = new Thickness(0, 3, 12, 0);
        top.Children.Add(tv);
        if (right != null) { Grid.SetColumn(right, 1); top.Children.Add(right); }
        sp.Children.Add(top); if (below != null) sp.Children.Add(below);
        return Card(sp, 16);
    }

    private ScrollViewer Page(params UIElement[] items)
    {
        var sp = new StackPanel { Margin = new Thickness(0, 0, 10, 0) };
        foreach (var i in items) sp.Children.Add(i);
        return new ScrollViewer { Content = sp, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
    }

    private UIElement Grid2(params UIElement[] cards)
    {
        var u = new UniformGrid { Columns = 2 }; foreach (var c in cards) u.Children.Add(c); return u;
    }

    // ---------- главная ----------
    private ScrollViewer PageHome()
    {
        faceImg = new Image { Width = 76, Height = 76, Stretch = Stretch.Uniform };
        RenderOptions.SetBitmapScalingMode(faceImg, BitmapScalingMode.NearestNeighbor);
        nameText = T("", "CardTitle"); statText = T("", "Muted");
        var info = new StackPanel { Margin = new Thickness(16, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center };
        info.Children.Add(nameText); info.Children.Add(T("Директор Фонда", "Muted")); info.Children.Add(statText);
        var prof = new DockPanel(); prof.Children.Add(faceImg); prof.Children.Add(info);
        var profCard = Card(prof); profCard.Margin = new Thickness(0, 0, 12, 12);
        var cfgInfo = new StackPanel();
        cfgInfo.Children.Add(T("КОНФИГУРАЦИЯ", "Section")); cfgInfo.Children.Add(T("SCP Tycoon · Fabric 1.20.1", "CardTitle"));
        cfgInfo.Children.Add(T("Версия закреплена: запускается только наш мод.", "Muted"));
        var row = new Grid(); row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(3, GridUnitType.Star) }); row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(2, GridUnitType.Star) });
        row.Children.Add(profCard); var cc = Card(cfgInfo); Grid.SetColumn(cc, 1); cc.Margin = new Thickness(0, 0, 0, 12); row.Children.Add(cc);

        UIElement news(string t, string d) { var sp = new StackPanel(); sp.Children.Add(T(t, "CardTitle", 4)); sp.Children.Add(T(d, "Muted")); return Card(sp); }
        var nu = new UniformGrid { Columns = 3 };
        nu.Children.Add(news("Подземный Фонд", "Секретная база под землёй, наверху — КПП, вышки и вертолётная площадка."));
        nu.Children.Add(news("Живые опыты", "Врач ведёт Класс-D через шлюзы, учёные наблюдают, SCP реагируют."));
        nu.Children.Add(news("События", "Побеги, пожары, блэкаут, бунт Класса-D и уровни тревоги."));
        RefreshProfile();
        return Page(BuildHero(), new Border { Height = 14 }, row, T("ЧТО НОВОГО", "Section"), nu);
    }

    private Border BuildHero()
    {
        var accent = (Color)Application.Current.Resources["AccentColor"];
        var hero = new Border { Height = 210, CornerRadius = new CornerRadius(16), BorderBrush = new SolidColorBrush(Color.FromArgb(30, 255, 255, 255)), BorderThickness = new Thickness(1) };
        hero.Background = new LinearGradientBrush
        {
            StartPoint = new Point(0, 0), EndPoint = new Point(1, 1),
            GradientStops = new GradientStopCollection {
                new GradientStop(Color.FromRgb(27, 28, 34), 0), new GradientStop(Color.FromRgb(17, 18, 22), 0.6),
                new GradientStop(Color.FromRgb((byte)(accent.R / 4), (byte)(accent.G / 4), (byte)(accent.B / 4)), 1) }
        };
        hero.SizeChanged += (_, e) => hero.Clip = new RectangleGeometry(new Rect(0, 0, e.NewSize.Width, e.NewSize.Height), 16, 16);
        var root = new Grid();

        var glow = new Ellipse { Width = 420, Height = 420, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 0, -30, 0),
            Fill = new RadialGradientBrush(Color.FromArgb(90, accent.R, accent.G, accent.B), Colors.Transparent) };
        var mark = new Rectangle { Width = 260, Height = 260, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 0, 60, 0), Opacity = 0.12,
            Fill = Brushes.White, OpacityMask = new ImageBrush(new BitmapImage(new Uri("pack://application:,,,/Assets/logo.png"))), RenderTransformOrigin = new Point(0.5, 0.5) };
        var rot = new RotateTransform(); mark.RenderTransform = rot;
        root.Children.Add(glow); root.Children.Add(mark);

        var particles = new Canvas { IsHitTestVisible = false };
        var rnd = new Random(3);
        for (int i = 0; i < 22; i++)
        {
            double sz = 1.5 + rnd.NextDouble() * 2;
            var p = new Ellipse { Width = sz, Height = sz, Fill = new SolidColorBrush(accent), Opacity = 0.2 + rnd.NextDouble() * 0.4 };
            Canvas.SetLeft(p, rnd.NextDouble() * 760); Canvas.SetTop(p, rnd.NextDouble() * 210); particles.Children.Add(p);
            if (cfg.Anim) p.BeginAnimation(Canvas.TopProperty, new DoubleAnimation(220, -10, TimeSpan.FromSeconds(6 + rnd.NextDouble() * 8)) { RepeatBehavior = RepeatBehavior.Forever, BeginTime = TimeSpan.FromSeconds(-rnd.NextDouble() * 8) });
        }
        root.Children.Add(particles);

        var figs = new Canvas { Width = 380, Height = 210, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 0, 20, 0) };
        (string kind, double x, double ph, double sc)[] list = { ("173", 70, 0.0, 3.0), ("096", 190, 0.8, 2.6), ("049", 310, 1.6, 3.0) };
        foreach (var f in list)
        {
            var fig = Figure(f.kind); Canvas.SetLeft(fig, f.x); Canvas.SetTop(fig, 196);
            var sway = new RotateTransform(); var shift = new TranslateTransform(); var scale = new ScaleTransform(f.sc, f.sc);
            fig.RenderTransform = new TransformGroup { Children = { scale, sway, shift } };
            if (cfg.Anim)
            {
                var ease = new SineEase { EasingMode = EasingMode.EaseInOut };
                sway.BeginAnimation(RotateTransform.AngleProperty, new DoubleAnimation(-2.2, 2.2, TimeSpan.FromSeconds(2.4)) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = ease, BeginTime = TimeSpan.FromSeconds(f.ph) });
                shift.BeginAnimation(TranslateTransform.XProperty, new DoubleAnimation(-7 * f.sc, 7 * f.sc, TimeSpan.FromSeconds(2.4)) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = ease, BeginTime = TimeSpan.FromSeconds(f.ph) });
            }
            figs.Children.Add(fig);
        }
        root.Children.Add(figs);

        if (cfg.Anim)
        {
            rot.BeginAnimation(RotateTransform.AngleProperty, new DoubleAnimation(0, 360, TimeSpan.FromSeconds(70)) { RepeatBehavior = RepeatBehavior.Forever });
            glow.BeginAnimation(OpacityProperty, new DoubleAnimation(0.55, 1, TimeSpan.FromSeconds(2)) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = new SineEase() });
        }

        var text = new StackPanel { Margin = new Thickness(28, 24, 0, 0), HorizontalAlignment = HorizontalAlignment.Left };
        text.Children.Add(new TextBlock { Text = "СТРОЙ   ·   ИССЛЕДУЙ   ·   СОДЕРЖИ", FontSize = 11, FontWeight = FontWeights.SemiBold, Foreground = new SolidColorBrush(accent) });
        text.Children.Add(new TextBlock { Text = "SCP: FOUNDATION", FontSize = 32, FontWeight = FontWeights.Black, Foreground = Brushes.White, Margin = new Thickness(0, 8, 0, 0) });
        text.Children.Add(new TextBlock { Text = "TYCOON", FontSize = 42, FontWeight = FontWeights.Black, Foreground = new SolidColorBrush(accent), Margin = new Thickness(0, -8, 0, 0) });
        text.Children.Add(new TextBlock { Text = "Постройте подземный Фонд, содержите аномалии\nи станьте настоящим директором.", Foreground = new SolidColorBrush(Color.FromRgb(201, 201, 212)), Margin = new Thickness(0, 6, 0, 0) });
        root.Children.Add(text);
        hero.Child = root;
        return hero;
    }

    /// <summary>Пиксельная фигура (низ по центру в 0,0).</summary>
    private static Canvas Figure(string kind)
    {
        var c = new Canvas { Width = 0, Height = 0 };
        void R(double x, double y, double w, double h, string col)
        {
            var r = new Rectangle { Width = w, Height = h, Fill = new SolidColorBrush((Color)ColorConverter.ConvertFromString(col)) };
            Canvas.SetLeft(r, x); Canvas.SetTop(r, y); c.Children.Add(r);
        }
        switch (kind)
        {
            case "173":
                R(-4, -12, 3.6, 12, "#A89C7E"); R(0.4, -12, 3.6, 12, "#988C70"); R(-4, -24, 8, 12, "#BDB08F"); R(-8, -24, 4, 12, "#A89C7E"); R(4, -24, 4, 12, "#A89C7E");
                R(-4, -32, 8, 8, "#CFC3A1"); R(-3, -30, 2, 2, "#1A1210"); R(1, -30, 2, 2, "#1A1210"); R(-2, -27, 4, 1, "#A8231B"); R(-3, -29, 1, 6, "#A8231B"); break;
            case "096":
                R(-3, -17, 2.6, 17, "#D8D2CB"); R(0.4, -17, 2.6, 17, "#CFC9C2"); R(-3.5, -34, 7, 17, "#E0DAD3"); R(-12, -34, 3.5, 22, "#D8D2CB"); R(8.5, -34, 3.5, 22, "#D8D2CB");
                R(-3.5, -43, 7, 9, "#ECE6DF"); R(-1.5, -38, 3, 4, "#8A1810"); R(-2.5, -41, 1.6, 1.6, "#1A1210"); R(0.9, -41, 1.6, 1.6, "#1A1210"); break;
            default:
                R(-4, -14, 3.6, 14, "#202026"); R(0.4, -14, 3.6, 14, "#202026"); R(-4.5, -26, 9, 12, "#2C2C34"); R(-8.5, -26, 4, 11, "#232329"); R(4.5, -26, 4, 11, "#232329");
                R(-4, -34, 8, 8, "#34343C"); R(-5, -36, 10, 3, "#1A1A1F"); R(-1.5, -30, 3, 6, "#D9D6C8"); R(-3, -32, 2, 2, "#FF4A3A"); R(1, -32, 2, 2, "#FF4A3A"); break;
        }
        return c;
    }

    // ---------- модули ----------
    private ScrollViewer PageModules()
    {
        string[] corners = { "Слева сверху", "Справа сверху", "Слева снизу", "Справа снизу" };
        return Page(T("Модули", "Title"), T("Каждый модуль реально применяется в игре при следующем запуске.", "Muted", 6),
            T("HUD", "Section"),
            Grid2(Module("Панель Фонда", "Баланс, персонал, тревога и исследования прямо на экране.", right: Sw(cfg.Hud, v => { cfg.Hud = v; cfg.Save(); })),
                  Module("Положение HUD", "Угол экрана для панели.", Chips(corners, cfg.HudCorner, v => { cfg.HudCorner = v; cfg.Save(); })),
                  Module("Размер HUD", "Масштаб панели информации.", Sl(60, 200, cfg.HudScale, "%", v => { cfg.HudScale = v; cfg.Save(); })),
                  Module("Прозрачность панелей", "Непрозрачность фона панелей в игре.", Sl(10, 100, cfg.HudOpacity, "%", v => { cfg.HudOpacity = v; cfg.Save(); })),
                  Module("Анимация HUD", "Плавное появление панелей.", right: Sw(cfg.HudAnim, v => { cfg.HudAnim = v; cfg.Save(); }))),
            T("ИНТЕРФЕЙС", "Section"),
            Grid2(Module("Пропускать меню", "Сразу открывать последний мир, минуя главное меню игры.", right: Sw(cfg.AutoJoin, v => { cfg.AutoJoin = v; cfg.Save(); }))),
            T("ОПТИМИЗАЦИЯ", "Section"),
            Grid2(Module("Лимит FPS", "Ограничивает частоту кадров.", Sl(30, 260, cfg.MaxFps, "", v => { cfg.MaxFps = v; cfg.Save(); })),
                  Module("Вертикальная синхронизация", "Убирает разрывы изображения.", right: Sw(cfg.VSync, v => { cfg.VSync = v; cfg.Save(); })),
                  Module("Дальность прорисовки", "Количество видимых чанков.", Sl(4, 32, cfg.Render, " ч.", v => { cfg.Render = v; cfg.Save(); }))));
    }

    // ---------- скины ----------
    private string SkinPath => Path.Combine(LauncherConfig.GameDir, "scp_skin.png");

    private BitmapSource? FaceOf(string path)
    {
        try
        {
            if (!File.Exists(path)) return null;
            var bi = new BitmapImage(); bi.BeginInit(); bi.CacheOption = BitmapCacheOption.OnLoad; bi.UriSource = new Uri(path); bi.EndInit();
            if (bi.PixelWidth != 64 || bi.PixelHeight < 32) return null;
            var dv = new DrawingVisual();
            using (var dc = dv.RenderOpen())
            {
                RenderOptions.SetBitmapScalingMode(dv, BitmapScalingMode.NearestNeighbor);
                dc.DrawImage(new CroppedBitmap(bi, new Int32Rect(8, 8, 8, 8)), new Rect(0, 0, 64, 64));
                dc.DrawImage(new CroppedBitmap(bi, new Int32Rect(40, 8, 8, 8)), new Rect(0, 0, 64, 64));
            }
            var rtb = new RenderTargetBitmap(64, 64, 96, 96, PixelFormats.Pbgra32); rtb.Render(dv); rtb.Freeze(); return rtb;
        }
        catch { return null; }
    }

    private void RefreshProfile()
    {
        var face = FaceOf(SkinPath);
        if (faceImg != null) faceImg.Source = face;
        if (skinBig != null) skinBig.Source = face;
        string who = cfg.Account == "microsoft" && cfg.MsName != "" ? cfg.MsName : cfg.Nick;
        if (nameText != null) nameText.Text = who;
        int m = cfg.Seconds / 60;
        if (statText != null) statText.Text = $"Запусков: {cfg.Launches}  ·  В игре: {m / 60} ч {m % 60} мин  ·  {(cfg.Account == "microsoft" && cfg.MsName != "" ? "Microsoft" : "Офлайн")}";
    }

    private ScrollViewer PageSkins()
    {
        skinBig = new Image { Width = 160, Height = 160 }; RenderOptions.SetBitmapScalingMode(skinBig, BitmapScalingMode.NearestNeighbor);
        var right = new StackPanel { Margin = new Thickness(22, 0, 0, 0) };
        right.Children.Add(T("Загрузите PNG 64×64 — он появится на вашем персонаже в игре. Обновить скин можно и внутри игры (Консоль → Обзор).", "Muted", 12));
        var btns = new WrapPanel();
        btns.Children.Add(Btn("Выбрать файл скина…", PickSkin)); btns.Children.Add(Btn("Сбросить", () => { if (File.Exists(SkinPath)) File.Delete(SkinPath); RefreshProfile(); }));
        right.Children.Add(btns);
        var slim = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 14, 0, 0) };
        slim.Children.Add(Sw(cfg.Slim, v => { cfg.Slim = v; cfg.Save(); })); slim.Children.Add(new TextBlock { Text = "Тонкие руки (Alex / slim)", Margin = new Thickness(12, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center });
        right.Children.Add(slim);
        var dp = new DockPanel(); dp.Children.Add(skinBig); dp.Children.Add(right);
        RefreshProfile();
        return Page(T("Скины", "Title", 10), Card(dp, 22));
    }

    private void PickSkin()
    {
        var dlg = new OpenFileDialog { Filter = "PNG (*.png)|*.png", Title = "Выберите скин" };
        if (dlg.ShowDialog() != true) return;
        try
        {
            var bi = new BitmapImage(new Uri(dlg.FileName));
            if (bi.PixelWidth != 64 || bi.PixelHeight != 64) { MessageBox.Show("Нужен PNG ровно 64×64 пикселя.", "Скин"); return; }
            Directory.CreateDirectory(LauncherConfig.GameDir); File.Copy(dlg.FileName, SkinPath, true); RefreshProfile();
        }
        catch (Exception e) { MessageBox.Show("Не удалось загрузить скин: " + e.Message, "Скин"); }
    }

    // ---------- аккаунт ----------
    private ScrollViewer PageAccount()
    {
        var nick = new TextBox { Text = cfg.Nick, MaxLength = 16, Style = S("Input"), Margin = new Thickness(0, 10, 0, 10) };
        nick.LostFocus += (_, _) => { var n = new string(nick.Text.Where(ch => char.IsLetterOrDigit(ch) || ch == '_').ToArray()); if (n == "") n = "Director"; nick.Text = n; cfg.Nick = n; cfg.Save(); RefreshProfile(); };
        var off = new StackPanel(); off.Children.Add(T("Офлайн-профиль", "CardTitle")); off.Children.Add(T("Игра без входа. Ник сохраняется в профиле.", "Muted")); off.Children.Add(nick);
        off.Children.Add(Btn("Играть офлайн", () => { cfg.Account = "offline"; cfg.Save(); RefreshMs(); RefreshProfile(); }));

        msState = T("", "Muted"); msState.Margin = new Thickness(0, 6, 0, 8);
        var cid = new TextBox { Text = cfg.MsClientId, Style = S("Input"), Margin = new Thickness(0, 0, 0, 10) };
        cid.LostFocus += (_, _) => { cfg.MsClientId = cid.Text.Trim(); cfg.Save(); };
        var ms = new StackPanel(); ms.Children.Add(T("Аккаунт Microsoft", "CardTitle")); ms.Children.Add(msState);
        ms.Children.Add(T("Нужен Azure Client ID (приложение «Mobile and desktop», разрешение XboxLive.signin, включён Public client flow). Вход по коду — пароль лаунчер не видит.", "Muted"));
        ms.Children.Add(new Border { Height = 8 }); ms.Children.Add(cid);
        var row = new WrapPanel(); row.Children.Add(Btn("Войти через Microsoft", MsLogin)); row.Children.Add(Btn("Выйти", () => { cfg.MsName = cfg.MsUuid = cfg.MsRefresh = ""; cfg.Account = "offline"; cfg.Save(); RefreshMs(); RefreshProfile(); }));
        ms.Children.Add(row);
        RefreshMs();
        var u = new UniformGrid { Columns = 2 }; u.Children.Add(Card(off)); u.Children.Add(Card(ms));
        return Page(T("Аккаунт", "Title", 10), u);
    }

    private void RefreshMs() { if (msState != null) msState.Text = cfg.MsName != "" ? "Вы вошли как " + cfg.MsName : "Не выполнен вход."; }

    private async void MsLogin()
    {
        if (cfg.MsClientId.Length < 8) { MessageBox.Show("Сначала вставьте Azure Client ID.", "Microsoft"); return; }
        try
        {
            var auth = new MicrosoftAuth(Dl.CreateClient());
            var acc = await auth.LoginAsync(cfg.MsClientId, (uri, code) => Dispatcher.Invoke(() =>
            {
                try { Clipboard.SetText(code); } catch { }
                Process.Start(new ProcessStartInfo(uri) { UseShellExecute = true });
                StatusTitle.Text = "Вход Microsoft"; StatusSub.Text = "Введите код " + code + " (скопирован) на открывшейся странице";
            }), CancellationToken.None);
            cfg.MsName = acc.Name; cfg.MsUuid = acc.Uuid; cfg.MsRefresh = acc.RefreshToken; cfg.Account = "microsoft"; cfg.Save();
            RefreshMs(); RefreshProfile(); StatusTitle.Text = "Готов к запуску"; StatusSub.Text = "Вы вошли как " + acc.Name;
        }
        catch (Exception e) { MessageBox.Show("Не удалось войти:\n" + e.Message, "Microsoft"); }
    }

    // ---------- настройки ----------
    private ScrollViewer PageSettings()
    {
        return Page(T("Настройки", "Title"), T("ОФОРМЛЕНИЕ", "Section"),
            Grid2(Module("Цветовая тема", "Акцентный цвет лаунчера и игры.", Chips(LauncherConfig.Accents.Keys.ToArray(), cfg.Accent, v => { cfg.Accent = v; cfg.Save(); ApplyTheme(); BuildPages(); BuildNav(); })),
                  Module("Анимации", "Плавные переходы и движение.", right: Sw(cfg.Anim, v => { cfg.Anim = v; cfg.Save(); }))),
            T("ИГРА", "Section"),
            Grid2(Module("Оперативная память", "Память для игры.", Sl(2, 16, cfg.Ram, " ГБ", v => { cfg.Ram = v; cfg.Save(); })),
                  Module("Разрешение", "Размер окна игры.", Chips(new[] { "1280x720", "1600x900", "1920x1080", "2560x1440" }, cfg.Res, v => { cfg.Res = v; cfg.Save(); })),
                  Module("Графика", "Качество графики.", Chips(new[] { "Низкая", "Средняя", "Высокая", "Ультра" }, cfg.Graphics, v => { cfg.Graphics = v; cfg.Save(); })),
                  Module("Язык", "Язык интерфейса игры.", Chips(new[] { "Русский", "English" }, cfg.Lang, v => { cfg.Lang = v; cfg.Save(); })),
                  Module("Полный экран", "Запуск на весь экран.", right: Sw(cfg.Fullscreen, v => { cfg.Fullscreen = v; cfg.Save(); }))),
            T("СЛУЖЕБНОЕ", "Section"),
            Card(new WrapPanel { Children = { Btn("Открыть папку игры", OpenDir), Btn("Открыть логи", () => OpenPath(Path.Combine(LauncherConfig.GameDir, "logs"))), Btn("Починить установку", Repair) } }));
    }

    private void OpenDir() => OpenPath(LauncherConfig.GameDir);
    private static void OpenPath(string p) { Directory.CreateDirectory(p); Process.Start(new ProcessStartInfo(p) { UseShellExecute = true }); }

    private void Repair()
    {
        if (MessageBox.Show("Удалить версии, Java и моды? Миры и скин сохранятся.", "Починка", MessageBoxButton.YesNo) != MessageBoxResult.Yes) return;
        foreach (var d in new[] { "versions", "mods", "libraries", "runtime", "natives" })
            try { var p = Path.Combine(LauncherConfig.GameDir, d); if (Directory.Exists(p)) Directory.Delete(p, true); } catch { }
        StatusTitle.Text = "Очищено"; StatusSub.Text = "Всё скачается заново при запуске.";
    }

    // ---------- о проекте ----------
    private ScrollViewer PageAbout()
    {
        var sp = new StackPanel();
        sp.Children.Add(T("SCP: Foundation Tycoon — тайкун о собственном подземном Фонде SCP: стройте комплекс, нанимайте персонал, содержите аномалии, проводите опыты и держите под контролем Совет О5.", "", 10));
        sp.Children.Add(T("Управление: клавиша K — меню Фонда; ПКМ по Консоли Директора. Тестовые команды: /scp help.", "Muted", 10));
        sp.Children.Add(T("Лаунчер открыт и не содержит упаковщиков/обфускации. Контрольные суммы релиза публикуются вместе с файлом.", "Muted"));
        return Page(T("О проекте", "Title", 10), Card(sp, 22));
    }

    // ---------- запуск ----------
    private async void OnPlay(object sender, RoutedEventArgs e)
    {
        PlayBtn.IsEnabled = false; cts = new CancellationTokenSource();
        cfg.Launches++; cfg.Save();
        StatusTitle.Foreground = new SolidColorBrush(Color.FromRgb(240, 180, 41));
        try
        {
            var http = Dl.CreateClient();
            var prog = new Progress<ScpLauncher.Core.Progress>(p => { StatusTitle.Text = p.Status; Bar.Value = p.Fraction; });
            string root = LauncherConfig.GameDir;
            var (vid, java) = await new Installer(root, http).EnsureAsync(prog, cts.Token);
            using (var res = typeof(MainWindow).Assembly.GetManifestResourceStream("mod.jar"))
                await ModSync.SyncAsync(root, res, "scp-foundation-tycoon.jar", http, prog, cts.Token);

            var opt = new LaunchOptions { Name = cfg.Nick, Uuid = LaunchBuilder.OfflineUuid(cfg.Nick), AccessToken = "0", UserType = "legacy", RamMb = cfg.Ram * 1024 };
            var wh = cfg.Res.Split('x'); opt.Width = int.Parse(wh[0]); opt.Height = int.Parse(wh[1]);
            if (cfg.Account == "microsoft" && cfg.MsRefresh != "" && cfg.MsClientId != "")
            {
                StatusTitle.Text = "Вход в аккаунт Microsoft…";
                var acc = await new MicrosoftAuth(http).RefreshAsync(cfg.MsClientId, cfg.MsRefresh, cts.Token);
                cfg.MsName = acc.Name; cfg.MsUuid = acc.Uuid; cfg.MsRefresh = acc.RefreshToken; cfg.Save();
                opt.Name = acc.Name; opt.Uuid = acc.Uuid; opt.AccessToken = acc.AccessToken; opt.UserType = "msa";
            }
            cfg.WriteGameFiles();
            StatusTitle.Text = "Запуск…";
            var psi = LaunchBuilder.Build(root, vid, java, opt);
            psi.RedirectStandardOutput = true;
            psi.RedirectStandardError = true;
            psi.CreateNoWindow = true;
            var proc = Process.Start(psi) ?? throw new InvalidOperationException("Не удалось запустить Java.");
            var stdoutTask = proc.StandardOutput.ReadToEndAsync();
            var stderrTask = proc.StandardError.ReadToEndAsync();
            StatusTitle.Text = "Игра запущена"; StatusSub.Text = "Ожидание окна Minecraft…"; Bar.Value = 1;
            var t0 = DateTime.Now; Hide();
            await proc.WaitForExitAsync();
            string stdout = await stdoutTask;
            string stderr = await stderrTask;
            cfg.Seconds += (int)(DateTime.Now - t0).TotalSeconds; cfg.Save(); RefreshProfile(); Show(); Activate();
            bool ok = proc.ExitCode == 0;
            StatusTitle.Text = ok ? "Готов к запуску" : "Игра завершилась с кодом " + proc.ExitCode;
            StatusTitle.Foreground = new SolidColorBrush(ok ? Color.FromRgb(76, 217, 138) : Color.FromRgb(255, 106, 94));
            if (ok)
            {
                StatusSub.Text = "Мир создаётся в меню игры";
            }
            else
            {
                string details = CollectLaunchDiagnostics(root, proc.ExitCode, stdout, stderr);
                StatusSub.Text = "Minecraft завершился сразу. Подробности сохранены в launcher-diagnostics.txt";
                MessageBox.Show(details, "Почему Minecraft закрылся", MessageBoxButton.OK, MessageBoxImage.Error);
            }
        }
        catch (Exception ex)
        {
            Show();
            StatusTitle.Text = "Ошибка"; StatusTitle.Foreground = new SolidColorBrush(Color.FromRgb(255, 106, 94)); StatusSub.Text = ex.Message;
            MessageBox.Show(ex.Message, "Ошибка запуска", MessageBoxButton.OK, MessageBoxImage.Error);
        }
        finally { PlayBtn.IsEnabled = true; }
    }
    private static string CollectLaunchDiagnostics(string root, int exitCode, string stdout, string stderr)
    {
        var parts = new List<string> { "Minecraft exit code: " + exitCode, "Java output:", stdout, "Java errors:", stderr };
        string crashDir = Path.Combine(root, "crash-reports");
        if (Directory.Exists(crashDir))
        {
            var latest = Directory.GetFiles(crashDir, "*.txt").OrderByDescending(File.GetLastWriteTimeUtc).FirstOrDefault();
            if (latest != null)
            {
                parts.Add("Latest crash report (" + Path.GetFileName(latest) + "):");
                parts.Add(File.ReadAllText(latest));
            }
        }
        string latestLog = Path.Combine(root, "logs", "latest.log");
        if (File.Exists(latestLog))
        {
            parts.Add("Latest Minecraft log (last 100 lines):");
            parts.Add(string.Join(Environment.NewLine, File.ReadLines(latestLog).TakeLast(100)));
        }
        string report = string.Join(Environment.NewLine + Environment.NewLine, parts.Where(x => !string.IsNullOrWhiteSpace(x)));
        if (report.Length > 14000) report = report[^14000..];
        string reportPath = Path.Combine(root, "launcher-diagnostics.txt");
        File.WriteAllText(reportPath, report);
        return report + Environment.NewLine + Environment.NewLine + "Отчёт сохранён: " + reportPath;
    }

}
