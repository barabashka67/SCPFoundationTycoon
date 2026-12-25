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

namespace ScpLauncher;

public partial class MainWindow : Window
{
    private readonly LauncherConfig cfg = LauncherConfig.Load();
    private readonly List<FrameworkElement> pages = new();
    private int current;
    private bool walking, building;
    private CancellationTokenSource? cts;
    private TextBlock? msState;
    private Canvas? model;
    private Image? skinBig;

    private static readonly (string name, string icon)[] Tabs =
    {
        ("Главная", "M3,11 L12,3 L21,11 M5,10 L5,20 L10,20 L10,14 L14,14 L14,20 L19,20 L19,10"),
        ("Скины", "M8,3 L3,7 L5,11 L7,10 L7,21 L17,21 L17,10 L19,11 L21,7 L16,3 C14,6 10,6 8,3 Z"),
        ("Аккаунт", "M12,4 A4,4 0 1 0 12.1,4 M4,21 C4,13 20,13 20,21"),
        ("Настройки", "M4,7 L20,7 M4,17 L20,17 M9,4 L9,10 M15,14 L15,20"),
        ("О проекте", "M12,3 A9,9 0 1 0 12.1,3 M12,11 L12,16 M12,8 L12,8.2"),
    };

    public MainWindow()
    {
        InitializeComponent();
        ApplyTheme();
        LogoMark.OpacityMask = new ImageBrush(new BitmapImage(new Uri("pack://application:,,,/logo.png")));
        BuildNav();
        BuildPages();
        Loaded += (_, _) => FadeIn(this, 0.35);
    }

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
    private void OnFolder(object sender, RoutedEventArgs e) => OpenDir();
    private void OnAccount(object sender, RoutedEventArgs e) => Go(2);

    private void BuildNav()
    {
        Nav.Children.Clear();
        for (int i = 0; i < Tabs.Length; i++)
        {
            int idx = i;
            var rb = new RadioButton { Content = Geometry.Parse(Tabs[i].icon), ToolTip = Tabs[i].name, GroupName = "nav", Style = S("NavIcon"), IsChecked = i == current };
            rb.Checked += (_, _) => { if (!building) Show(idx, true); };
            Nav.Children.Add(rb);
        }
    }

    private void Go(int idx) => ((RadioButton)Nav.Children[idx]).IsChecked = true;

    private void Show(int idx, bool animate)
    {
        current = idx; PageTitle.Text = Tabs[idx].name;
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
        pages.Add(PageHome()); pages.Add(PageSkins()); pages.Add(PageAccount()); pages.Add(PageSettings()); pages.Add(PageAbout());
        foreach (var p in pages) Pages.Children.Add(p);
        building = false;
        RefreshProfile(); Show(current, false);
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
    private FrameworkElement PageHome()
    {
        var accent = (Color)Application.Current.Resources["AccentColor"];
        var left = new DockPanel { Margin = new Thickness(0, 0, 16, 0), LastChildFill = false };
        void Top(FrameworkElement e) { DockPanel.SetDock(e, Dock.Top); left.Children.Add(e); }
        Top(BuildHero(accent));
        var title = T("SCP: Foundation Tycoon"); title.FontSize = 34; title.FontWeight = FontWeights.ExtraBold; title.Margin = new Thickness(2, 14, 0, 2); Top(title);
        Top(T("Подземный комплекс, аномалии и Совет О5. Нажмите «Играть».", "Muted", 14));
        var stats = new UniformGrid { Columns = 3 };
        int m = cfg.Seconds / 60;
        foreach (var (l, v) in new[] { ("ПАМЯТЬ", cfg.Ram + " ГБ"), ("В ИГРЕ", $"{m / 60} ч {m % 60} мин"), ("ЗАПУСКОВ", cfg.Launches.ToString()) })
        {
            var sp = new StackPanel(); sp.Children.Add(T(l, "Muted")); sp.Children.Add(T(v, "CardTitle"));
            stats.Children.Add(Card(sp, 14));
        }
        Top(stats);

        var skin = new DockPanel();
        var head = new DockPanel(); DockPanel.SetDock(head, Dock.Top);
        var chips = Chips(new[] { "Покой", "Шаг" }, walking ? "Шаг" : "Покой", v => { walking = v == "Шаг"; DrawModel(); });
        chips.Margin = new Thickness(0); DockPanel.SetDock(chips, Dock.Right); head.Children.Add(chips);
        var ht = T("ВАШ СКИН", "CardTitle"); ht.VerticalAlignment = VerticalAlignment.Center; head.Children.Add(ht);
        skin.Children.Add(head);
        var btns = new UniformGrid { Columns = 2 }; DockPanel.SetDock(btns, Dock.Bottom);
        btns.Children.Add(Btn("Скины", () => Go(1))); btns.Children.Add(Btn("Аккаунт", () => Go(2)));
        skin.Children.Add(btns);
        model = new Canvas { Width = 160, Height = 320 };
        skin.Children.Add(new Viewbox { Child = model, Margin = new Thickness(0, 14, 0, 14) });
        var panel = Card(skin, 16); panel.Margin = new Thickness(0);

        var g = new Grid();
        g.ColumnDefinitions.Add(new ColumnDefinition()); g.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(290) });
        g.Children.Add(left); Grid.SetColumn(panel, 1); g.Children.Add(panel);
        return g;
    }

    private Border BuildHero(Color accent)
    {
        var hero = new Border { Height = 230, CornerRadius = new CornerRadius(22), BorderBrush = new SolidColorBrush(Color.FromArgb(30, 255, 255, 255)), BorderThickness = new Thickness(1),
            Background = new LinearGradientBrush(Color.FromRgb(36, 37, 46), Color.FromRgb(10, 10, 13), 90) };
        hero.SizeChanged += (_, e) => hero.Clip = new RectangleGeometry(new Rect(0, 0, e.NewSize.Width, e.NewSize.Height), 22, 22);
        var root = new Grid();
        var sky = new Canvas();
        var rnd = new Random(7);
        for (int i = 0; i < 70; i++)
        {
            var star = new Rectangle { Width = 2, Height = 2, Fill = Brushes.White, Opacity = 0.2 + rnd.NextDouble() * 0.6 };
            Canvas.SetLeft(star, rnd.NextDouble() * 760); Canvas.SetTop(star, rnd.NextDouble() * 170); sky.Children.Add(star);
            if (cfg.Anim && i % 3 == 0) star.BeginAnimation(OpacityProperty, new DoubleAnimation(0.1, 0.9, TimeSpan.FromSeconds(1 + rnd.NextDouble() * 2)) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever });
        }
        root.Children.Add(sky);
        var halo = new Ellipse { Width = 300, Height = 300, VerticalAlignment = VerticalAlignment.Top, Margin = new Thickness(0, -130, 0, 0), Fill = new RadialGradientBrush(Color.FromArgb(120, 225, 230, 255), Colors.Transparent) };
        var moon = new Rectangle { Width = 46, Height = 46, Fill = Brushes.White, VerticalAlignment = VerticalAlignment.Top, Margin = new Thickness(0, 18, 0, 0), RenderTransformOrigin = new Point(0.5, 0.5) };
        var float_ = new TranslateTransform();
        moon.RenderTransform = new TransformGroup { Children = { new RotateTransform(45), float_ } };
        if (cfg.Anim) float_.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(-4, 6, TimeSpan.FromSeconds(3)) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = new SineEase { EasingMode = EasingMode.EaseInOut } });
        root.Children.Add(halo); root.Children.Add(moon);

        var figs = new Canvas { Width = 300, Height = 230, HorizontalAlignment = HorizontalAlignment.Right, VerticalAlignment = VerticalAlignment.Bottom };
        (string kind, double x, double sc)[] list = { ("173", 60, 3.0), ("096", 150, 2.8), ("049", 240, 3.0) };
        int n = 0;
        foreach (var f in list)
        {
            var fig = Figure(f.kind); Canvas.SetLeft(fig, f.x); Canvas.SetTop(fig, 222);
            var sway = new RotateTransform();
            fig.RenderTransform = new TransformGroup { Children = { new ScaleTransform(f.sc, f.sc), sway } };
            if (cfg.Anim) sway.BeginAnimation(RotateTransform.AngleProperty, new DoubleAnimation(-2.5, 2.5, TimeSpan.FromSeconds(2.2)) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, BeginTime = TimeSpan.FromSeconds(n++ * 0.6), EasingFunction = new SineEase { EasingMode = EasingMode.EaseInOut } });
            figs.Children.Add(fig);
        }
        root.Children.Add(figs);

        var pills = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Bottom, HorizontalAlignment = HorizontalAlignment.Left, Margin = new Thickness(20) };
        foreach (var p in new[] { "1.20.1", "Fabric", "Одиночная игра", "v2.2" })
            pills.Children.Add(new Border { CornerRadius = new CornerRadius(16), Background = new SolidColorBrush(Color.FromArgb(170, 14, 14, 18)), BorderBrush = new SolidColorBrush(Color.FromArgb(40, 255, 255, 255)), BorderThickness = new Thickness(1), Padding = new Thickness(14, 7, 14, 7), Margin = new Thickness(0, 0, 8, 0), Child = T(p, "CardTitle") });
        root.Children.Add(pills);
        root.Children.Add(new Rectangle { Height = 3, VerticalAlignment = VerticalAlignment.Bottom, Fill = new SolidColorBrush(accent) });
        hero.Child = root;
        return hero;
    }

    // ---------- скин ----------
    private string SkinPath => Path.Combine(LauncherConfig.GameDir, "scp_skin.png");

    private BitmapSource LoadSkin()
    {
        try
        {
            if (File.Exists(SkinPath))
            {
                var bi = new BitmapImage(); bi.BeginInit(); bi.CacheOption = BitmapCacheOption.OnLoad; bi.CreateOptions = BitmapCreateOptions.IgnoreImageCache; bi.UriSource = new Uri(SkinPath); bi.EndInit();
                if (bi.PixelWidth == 64 && bi.PixelHeight >= 32) return bi;
            }
        }
        catch { /* повреждённый файл — показываем стандартный */ }
        return DefaultSkin();
    }

    /// <summary>Стандартный «директор»: тёмный костюм и красный галстук.</summary>
    private static BitmapSource DefaultSkin()
    {
        var px = new byte[64 * 64 * 4];
        void F(int x, int y, int w, int h, uint c)
        {
            for (int j = y; j < y + h; j++)
                for (int i = x; i < x + w; i++) { int o = (j * 64 + i) * 4; px[o] = (byte)c; px[o + 1] = (byte)(c >> 8); px[o + 2] = (byte)(c >> 16); px[o + 3] = 255; }
        }
        F(8, 8, 8, 8, 0xD9B090); F(8, 8, 8, 2, 0x2A2220); F(9, 12, 2, 1, 0x20242C); F(13, 12, 2, 1, 0x20242C); F(10, 14, 4, 1, 0x8A5A4A);
        F(20, 20, 8, 12, 0x23252D); F(23, 20, 2, 9, 0xB3261E); F(22, 20, 1, 3, 0xE8E8EC); F(25, 20, 1, 3, 0xE8E8EC);
        foreach (var (x, y) in new[] { (44, 20), (36, 52) }) { F(x, y, 4, 12, 0x23252D); F(x, y + 10, 4, 2, 0xD9B090); }
        foreach (var (x, y) in new[] { (4, 20), (20, 52) }) { F(x, y, 4, 12, 0x17181E); F(x, y + 10, 4, 2, 0x0C0C10); }
        var bmp = BitmapSource.Create(64, 64, 96, 96, PixelFormats.Bgra32, null, px, 64 * 4); bmp.Freeze(); return bmp;
    }

    private BitmapSource FaceOf(BitmapSource skin)
    {
        var dv = new DrawingVisual();
        RenderOptions.SetBitmapScalingMode(dv, BitmapScalingMode.NearestNeighbor);
        using (var dc = dv.RenderOpen())
        {
            dc.DrawImage(new CroppedBitmap(skin, new Int32Rect(8, 8, 8, 8)), new Rect(0, 0, 64, 64));
            dc.DrawImage(new CroppedBitmap(skin, new Int32Rect(40, 8, 8, 8)), new Rect(0, 0, 64, 64));
        }
        var rtb = new RenderTargetBitmap(64, 64, 96, 96, PixelFormats.Pbgra32); rtb.Render(dv); rtb.Freeze(); return rtb;
    }

    /// <summary>Фигурка игрока из частей скина (вид спереди) с анимацией покоя или шага.</summary>
    private void DrawModel()
    {
        if (model == null) return;
        model.Children.Clear();
        var skin = LoadSkin(); bool full = skin.PixelHeight >= 64; int aw = cfg.Slim && full ? 3 : 4;
        const double u = 10;
        void Part(double x, double y, int w, int h, int sx, int sy, int ox, int oy, double pivotY, double angle, double lift)
        {
            var group = new Canvas { Width = w * u, Height = h * u };
            void Layer(int tx, int ty)
            {
                if (tx < 0 || ty + h > skin.PixelHeight) return;
                var img = new Image { Source = new CroppedBitmap(skin, new Int32Rect(tx, ty, w, h)), Width = w * u, Height = h * u, Stretch = Stretch.Fill };
                RenderOptions.SetBitmapScalingMode(img, BitmapScalingMode.NearestNeighbor); group.Children.Add(img);
            }
            Layer(sx, sy); Layer(ox, oy);
            Canvas.SetLeft(group, x * u); Canvas.SetTop(group, y * u);
            var rot = new RotateTransform(0, w * u / 2, pivotY); var mv = new TranslateTransform();
            group.RenderTransform = new TransformGroup { Children = { rot, mv } };
            if (cfg.Anim)
            {
                var dur = TimeSpan.FromSeconds(walking ? 0.55 : 2.0);
                var ease = new SineEase { EasingMode = EasingMode.EaseInOut };
                if (angle != 0) rot.BeginAnimation(RotateTransform.AngleProperty, new DoubleAnimation(-angle, angle, dur) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = ease });
                if (lift != 0) mv.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(Math.Min(0, lift), Math.Max(0, lift), dur) { AutoReverse = true, RepeatBehavior = RepeatBehavior.Forever, EasingFunction = ease });
            }
            model.Children.Add(group);
        }
        double arm = walking ? 9 : 2.5, step = walking ? 9 : 0;
        Part(4, 20, 4, 12, 4, 20, full ? 4 : -1, 36, 0, 0, -step);
        Part(8, 20, 4, 12, full ? 20 : 4, full ? 52 : 20, full ? 4 : -1, 52, 0, 0, step);
        Part(4, 8, 8, 12, 20, 20, full ? 20 : -1, 36, 0, 0, walking ? 3 : 0);
        Part(4 - aw, 8, aw, 12, 44, 20, full ? 44 : -1, 36, u, arm, 0);
        Part(12, 8, aw, 12, full ? 36 : 44, full ? 52 : 20, full ? 52 : -1, 52, u, -arm, 0);
        Part(4, 0, 8, 8, 8, 8, 40, 8, 8 * u, walking ? 0 : 1.5, walking ? 3 : 0);
    }

    private void RefreshProfile()
    {
        var skin = LoadSkin();
        ChipFace.Source = FaceOf(skin);
        if (skinBig != null) skinBig.Source = FaceOf(skin);
        bool ms = cfg.Account == "microsoft" && cfg.MsName != "";
        ChipName.Text = ms ? cfg.MsName : cfg.Nick;
        Mode.Text = ms ? "● Microsoft" : "● Офлайн";
        DrawModel();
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

    private FrameworkElement PageSkins()
    {
        skinBig = new Image { Width = 160, Height = 160 }; RenderOptions.SetBitmapScalingMode(skinBig, BitmapScalingMode.NearestNeighbor);
        var right = new StackPanel { Margin = new Thickness(22, 0, 0, 0) };
        right.Children.Add(T("Загрузите PNG 64×64 — он появится на вашем персонаже в игре.", "Muted", 12));
        var btns = new WrapPanel();
        btns.Children.Add(Btn("Выбрать файл скина…", PickSkin)); btns.Children.Add(Btn("Сбросить", () => { if (File.Exists(SkinPath)) File.Delete(SkinPath); RefreshProfile(); }));
        right.Children.Add(btns);
        var slim = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 14, 0, 0) };
        slim.Children.Add(Sw(cfg.Slim, v => { cfg.Slim = v; cfg.Save(); DrawModel(); })); slim.Children.Add(new TextBlock { Text = "Тонкие руки (slim)", Margin = new Thickness(12, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center });
        right.Children.Add(slim);
        var dp = new DockPanel(); dp.Children.Add(skinBig); dp.Children.Add(right);
        return Page(Card(dp, 22));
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
    private FrameworkElement PageAccount()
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
        return Page(u);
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

    // ---------- настройки и модули ----------
    private ScrollViewer PageSettings()
    {
        string[] corners = { "Слева сверху", "Справа сверху", "Слева снизу", "Справа снизу" };
        return Page(T("ИГРА", "Section"),
            Grid2(Module("Оперативная память", "Память для игры.", Sl(2, 16, cfg.Ram, " ГБ", v => { cfg.Ram = v; cfg.Save(); })),
                  Module("Разрешение", "Размер окна игры.", Chips(new[] { "1280x720", "1600x900", "1920x1080", "2560x1440" }, cfg.Res, v => { cfg.Res = v; cfg.Save(); })),
                  Module("Графика", "Качество графики.", Chips(new[] { "Низкая", "Средняя", "Высокая", "Ультра" }, cfg.Graphics, v => { cfg.Graphics = v; cfg.Save(); })),
                  Module("Язык", "Язык игры.", Chips(new[] { "Русский", "English" }, cfg.Lang, v => { cfg.Lang = v; cfg.Save(); })),
                  Module("Лимит FPS", "Ограничение кадров.", Sl(30, 260, cfg.MaxFps, "", v => { cfg.MaxFps = v; cfg.Save(); })),
                  Module("Дальность прорисовки", "Видимые чанки.", Sl(4, 32, cfg.Render, " ч.", v => { cfg.Render = v; cfg.Save(); })),
                  Module("Полный экран", "Запуск на весь экран.", right: Sw(cfg.Fullscreen, v => { cfg.Fullscreen = v; cfg.Save(); })),
                  Module("Вертикальная синхронизация", "Без разрывов кадра.", right: Sw(cfg.VSync, v => { cfg.VSync = v; cfg.Save(); }))),
            T("ПАНЕЛЬ В ИГРЕ", "Section"),
            Grid2(Module("HUD Фонда", "Баланс, персонал, тревога.", right: Sw(cfg.Hud, v => { cfg.Hud = v; cfg.Save(); })),
                  Module("Положение", "Угол экрана.", Chips(corners, cfg.HudCorner, v => { cfg.HudCorner = v; cfg.Save(); })),
                  Module("Размер", "Масштаб панели.", Sl(60, 200, cfg.HudScale, "%", v => { cfg.HudScale = v; cfg.Save(); })),
                  Module("Прозрачность", "Непрозрачность фона.", Sl(10, 100, cfg.HudOpacity, "%", v => { cfg.HudOpacity = v; cfg.Save(); })),
                  Module("Пропускать меню", "Сразу открывать последний мир.", right: Sw(cfg.AutoJoin, v => { cfg.AutoJoin = v; cfg.Save(); }))),
            T("ОФОРМЛЕНИЕ", "Section"),
            Grid2(Module("Цветовая тема", "Акцент лаунчера и игры.", Chips(LauncherConfig.Accents.Keys.ToArray(), cfg.Accent, v => { cfg.Accent = v; cfg.Save(); ApplyTheme(); Dispatcher.BeginInvoke(new Action(BuildPages)); })),
                  Module("Анимации", "Движение и переходы.", right: Sw(cfg.Anim, v => { cfg.Anim = v; cfg.Save(); Dispatcher.BeginInvoke(new Action(BuildPages)); }))),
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

    private ScrollViewer PageAbout()
    {
        var sp = new StackPanel();
        sp.Children.Add(T("SCP: Foundation Tycoon — тайкун о подземном Фонде: стройте комплекс, содержите аномалии, проводите опыты и держите под контролем Совет О5.", "", 10));
        sp.Children.Add(T("В игре: K — меню Фонда, ПКМ по терминалам, лифт — ПКМ по площадке, /scp help — тестовые команды.", "Muted", 10));
        sp.Children.Add(T("Без упаковщиков и обфускации. Загрузки только с серверов Mojang, Fabric и Modrinth.", "Muted"));
        return Page(Card(sp, 22));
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
            var proc = Process.Start(psi) ?? throw new InvalidOperationException("Не удалось запустить Java.");
            var stdoutTask = proc.StandardOutput.ReadToEndAsync();
            var stderrTask = proc.StandardError.ReadToEndAsync();
            StatusTitle.Text = "Игра запущена"; StatusSub.Text = "Закройте игру, чтобы вернуться."; Bar.Value = 1;
            var t0 = DateTime.Now; Hide();
            await proc.WaitForExitAsync();
            string stdout = await stdoutTask, stderr = await stderrTask;
            string logDir = Path.Combine(root, "logs");
            Directory.CreateDirectory(logDir);
            string launchLog = Path.Combine(logDir, "launcher-latest.log");
            File.WriteAllText(launchLog,
                "SCP Foundation Tycoon · Minecraft 1.20.1 · Fabric\r\n" +
                "Exit code: " + proc.ExitCode + "\r\n\r\n" +
                "=== STDOUT ===\r\n" + stdout + "\r\n=== STDERR ===\r\n" + stderr,
                System.Text.Encoding.UTF8);
            cfg.Seconds += (int)(DateTime.Now - t0).TotalSeconds; cfg.Save(); RefreshProfile(); Show(); Activate();
            bool ok = proc.ExitCode == 0;
            StatusTitle.Text = ok ? "Готов к запуску" : "Игра завершилась с кодом " + proc.ExitCode;
            StatusTitle.Foreground = new SolidColorBrush(ok ? Color.FromRgb(236, 236, 241) : Color.FromRgb(255, 106, 94));
            StatusSub.Text = ok ? "FABRIC · 1.20.1" : "Подробности сохранены: logs\\launcher-latest.log";
            if (!ok)
            {
                string details = (stderr + "\r\n" + stdout).Trim();
                if (details.Length > 5000) details = details[^5000..];
                MessageBox.Show("Minecraft завершился с ошибкой. Подробный отчёт сохранён в папке logs.\n\n" +
                    (details.Length == 0 ? "Java завершилась без текстового отчёта." : details),
                    "Ошибка Minecraft", MessageBoxButton.OK, MessageBoxImage.Error);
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
}
