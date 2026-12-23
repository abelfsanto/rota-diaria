package pt.rotadiaria.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int PAPER=0xFFF1F6F4, INK=0xFF142E29, MUTE=0xFF44615B, GREEN=0xFF006856, WHITE=Color.WHITE;
    private static final int LOCATION=10, NOTIFICATIONS=11, CSV=21, GPX=22, CSV_SHIFTS=23;
    private static final Locale PT=Locale.forLanguageTag("pt-PT");
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm",PT).withResolverStyle(ResolverStyle.STRICT);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private DriveStore store; private LinearLayout shell,content; private TextView live;
    private int tab=0, period=0; private long exportId;
    private static final String[] PLATFORMS={"Bolt","Uber","Particular","Outra"};
    private final Runnable tick=new Runnable() { @Override public void run() {
        if(live!=null&&tab==0)refreshLive(); handler.postDelayed(this,1800);
    }};
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);store=new DriveStore(this);
        if(b!=null){tab=b.getInt("tab");period=b.getInt("period");exportId=b.getLong("exportId");}
        render();
    }
    @Override protected void onResume(){super.onResume();render();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);if(store!=null)store.close();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("tab",tab);b.putInt("period",period);b.putLong("exportId",exportId);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private GradientDrawable bg(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;}
    private TextView text(String s,int size,int c,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(c);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;
    }
    private void label(LinearLayout l,String s,int size,boolean bold){TextView v=text(s,size,bold?INK:MUTE,bold);l.addView(v);}
    private void gap(LinearLayout l,int n){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private LinearLayout card(String title){LinearLayout c=vertical();c.setBackground(bg(WHITE,17));c.setPadding(dp(16),dp(15),dp(16),dp(15));content.addView(c);if(!title.isEmpty()){label(c,title,18,true);gap(c,7);}return c;}
    private Button btn(LinearLayout target,String title,boolean primary,Runnable action) {
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(15);b.setMinHeight(dp(50));b.setTextColor(primary?WHITE:GREEN);
        b.setBackgroundTintList(ColorStateList.valueOf(primary?GREEN:0xFFE0F0EA));
        target.addView(b);b.setOnClickListener(v->run(action));return b;
    }
    private void run(Runnable task){try{task.run();}catch(RuntimeException e){tell("Não foi possível",e.getMessage()==null?"Verifica os dados e tenta novamente.":e.getMessage());}}
    private void tell(String title,String message){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    private void confirm(String title,String message,Runnable action){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,w)->run(action)).show();}
    private void render(){
        live=null;shell=vertical();shell.setBackgroundColor(PAPER);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);shell.requestApplyInsets();
        LinearLayout header=vertical();header.setPadding(dp(18),dp(10),dp(18),dp(8));shell.addView(header);
        label(header,"ROTA DIÁRIA",23,true);label(header,"Diário de condução · só neste dispositivo",13,false);
        LinearLayout nav=new LinearLayout(this);nav.setPadding(dp(8),0,dp(8),0);shell.addView(nav);
        for(int i=0;i<3;i++){final int index=i;Button b=btn(nav,new String[]{"Agora","Histórico","Resumo"}[i],tab==i,()->{tab=index;render();});b.setLayoutParams(new LinearLayout.LayoutParams(0,dp(52),1));}
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        content=vertical();content.setPadding(dp(14),dp(8),dp(14),dp(24));scroll.addView(content);
        if(tab==0)home();else if(tab==1)history();else insights();
    }
    private DriveStore.Trip trip(long id){return store.trip(id);}
    private DriveStore.Shift shift(long id){return store.shift(id);}
    private void home(){
        long sid=store.activeShift(), tid=store.activeTrip();LinearLayout c=card("Turno e viagem");
        live=text("",16,INK,false);c.addView(live);refreshLive();gap(c,6);
        if(sid==0){btn(c,"Iniciar turno",true,()->{store.startShift(System.currentTimeMillis());render();});}
        else if(tid==0){
            btn(c,"Iniciar viagem",true,this::beginTrip);
            btn(c,"Terminar turno",false,()->confirm("Terminar o turno?","As horas ficam guardadas.",()->{store.finishShift(sid,System.currentTimeMillis());render();}));
        }else{
            btn(c,"Ativar ou retomar GPS",true,this::permitGps);
            if(TrackingService.isTracking())btn(c,"Pausar GPS",false,()->{startService(new Intent(this,TrackingService.class).setAction(TrackingService.ACTION_STOP));handler.postDelayed(()->{if(tab==0&&!isFinishing())render();},500);});
            btn(c,"Terminar viagem",false,()->finishTrip(tid));
        }
        gap(content,12);
        LinearLayout daily=card("Os teus números");label(daily,"O separador Resumo separa horas de turno, tempo em viagem, quilómetros pagos e vazios e saldo após os custos que registaste.",15,false);
        gap(content,12);LinearLayout priv=card("GPS e privacidade");
        label(priv,"O GPS é opcional. Quando está ativo, fica uma notificação que te permite pará-lo. Se o Android encerrar o serviço, abre a app para retomar. Usa os controlos com o carro parado.",15,false);
    }
    private void refreshLive(){
        if(live==null)return;
        long sid=store.activeShift(),tid=store.activeTrip(),now=System.currentTimeMillis();
        DriveStore.Shift s=sid==0?null:shift(sid);DriveStore.Trip t=tid==0?null:trip(tid);
        live.setText((s==null?"Sem turno ativo":"Turno: "+duration(now-s.start))+
                (t==null?"":"\n"+(t.paid?"Com passageiro":"Em vazio")+" · "+km(t.meters)+" · "+duration(now-t.start)+"\n"+TrackingService.status(this)));
    }
    private void beginTrip(){
        optionsForm("Nova viagem",new String[]{"Plataforma"},new String[]{"Uber"},true,(f,p,paid)->{
            store.startTrip(store.activeShift(),System.currentTimeMillis(),p,paid);render();
        });
    }
    private void permitGps(){
        if(store.activeTrip()==0)return;
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION);
        }else requestNotificationAndStart();
    }
    private void requestNotificationAndStart(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFICATIONS);
        }else startGps();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] values){
        super.onRequestPermissionsResult(code,p,values);
        if(code==LOCATION){
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)requestNotificationAndStart();
            else tell("GPS não iniciado","O percurso pede localização precisa. A viagem continua aberta: podes registar os quilómetros manualmente.");
        }else if(code==NOTIFICATIONS){
            if(Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)startGps();
            else tell("GPS não iniciado","Permite as notificações da Rota Diária nas definições para puderes parar a gravação a qualquer altura. A viagem continua aberta, sem GPS.");
        }
    }
    private void startGps(){if(store.activeTrip()==0)return;run(()->{startForegroundService(new Intent(this,TrackingService.class).setAction(TrackingService.ACTION_START).putExtra(TrackingService.EXTRA_TRIP_ID,store.activeTrip()));handler.postDelayed(()->{if(tab==0&&!isFinishing())render();},500);});}
    private void stopGps(){stopService(new Intent(this,TrackingService.class));}
    private void finishTrip(long id){
        DriveStore.Trip t=trip(id);if(t==null)return;
        form("Fechar viagem",new String[]{"Recebido (€)","Custos desta viagem (€)","Nota (opcional)"},new String[]{"0","0",""},f->{
            long revenue=money(f[0]),cost=money(f[1]);store.finishTrip(id,System.currentTimeMillis(),revenue,cost,f[2]);stopGps();render();
        });
    }
    private void history(){
        LinearLayout h=card("Registos guardados");btn(h,"Adicionar turno anterior",true,this::manualShift);btn(h,"Adicionar viagem manual",false,this::manualTrip);
        btn(h,"Exportar viagens (CSV)",false,()->chooseFile(CSV,"RotaDiaria_viagens.csv","text/csv"));
        btn(h,"Exportar turnos (CSV)",false,()->chooseFile(CSV_SHIFTS,"RotaDiaria_turnos.csv","text/csv"));gap(content,12);
        LinearLayout tbox=card("Viagens");
        List<DriveStore.Trip> trips=store.trips();
        if(trips.isEmpty())label(tbox,"Ainda não há viagens.",15,false);
        for(DriveStore.Trip t:trips){btn(tbox,formatDate(t.start)+" · "+t.platform+" · "+km(t.meters),false,()->tripDetails(t.id));}
        gap(content,12);LinearLayout sbox=card("Turnos");
        List<DriveStore.Shift> shifts=store.shifts();
        if(shifts.isEmpty())label(sbox,"Ainda não há turnos.",15,false);
        for(DriveStore.Shift s:shifts){btn(sbox,formatDate(s.start)+" · "+(s.end==0?"Ativo":duration(s.end-s.start)),false,()->shiftDetails(s));}
    }
    private void shiftDetails(DriveStore.Shift s){
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle("Turno").setMessage(formatDate(s.start)+"\n"+(s.end==0?"Ainda ativo":formatDate(s.end)+" · "+duration(s.end-s.start))).setPositiveButton("Fechar",null);
        if(s.end>0)d.setNeutralButton("Apagar",(v,w)->confirm("Apagar turno?","Isto apaga também as viagens e os percursos deste turno.",()->{store.deleteShift(s.id);render();}));d.show();
    }
    private void tripDetails(long id){
        DriveStore.Trip t=trip(id);if(t==null)return;List<DriveStore.Point> route=store.points(id);
        LinearLayout box=vertical();box.setPadding(dp(16),dp(4),dp(16),dp(12));
        label(box,formatDate(t.start)+" · "+(t.paid?"Com passageiro":"Em vazio"),15,true);
        label(box,km(t.meters)+" · "+duration((t.end==0?System.currentTimeMillis():t.end)-t.start)+(t.distanceManual?" · distância manual":""),15,false);
        label(box,"Recebido "+euros(t.revenueCents)+" · custos "+euros(t.costsCents),15,false);
        if(!t.note.isEmpty())label(box,t.note,15,false);
        if(route.size()>1){box.addView(new RouteView(route),new LinearLayout.LayoutParams(-1,dp(190)));label(box,"Traçado offline sem mapa de ruas.",13,false);}
        else label(box,"Sem pontos suficientes para desenhar o percurso.",14,false);
        ScrollView body=new ScrollView(this);body.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t.platform).setView(body).setPositiveButton("Fechar",null).create();
        if(!route.isEmpty())btn(box,"Exportar percurso GPX",false,()->{exportId=id;dialog.dismiss();chooseFile(GPX,"RotaDiaria_"+id+".gpx","application/gpx+xml");});
        if(t.end!=0){
            btn(box,"Corrigir quilómetros",false,()->{dialog.dismiss();form("Distância manual",new String[]{"Quilómetros"},new String[]{String.format(PT,"%.2f",t.meters/1000)},f->{store.overrideDistance(id,decimal(f[0]).doubleValue());render();});});
            btn(box,"Apagar viagem",false,()->{dialog.dismiss();confirm("Apagar viagem?","O percurso e os valores serão removidos deste dispositivo.",()->{store.deleteTrip(id);render();});});
        }
        dialog.show();
    }
    private void manualShift(){String now=formatDate(System.currentTimeMillis());form("Turno anterior",new String[]{"Início (dd/mm/aaaa hh:mm)","Fim (dd/mm/aaaa hh:mm)"},new String[]{now,now},f->{store.addManualShift(parseDate(f[0]),parseDate(f[1]));render();});}
    private void manualTrip(){
        List<DriveStore.Shift> shifts=store.shifts();if(shifts.isEmpty()){tell("Primeiro regista um turno","Cria um turno anterior ou inicia um turno normal.");return;}
        String[] list=new String[shifts.size()];
        for(int i=0;i<list.length;i++)list[i]=formatDate(shifts.get(i).start)+(shifts.get(i).end==0?" · ativo":"");
        new AlertDialog.Builder(this).setTitle("Escolhe o turno da viagem").setItems(list,(d,pos)->{
            DriveStore.Shift s=shifts.get(pos);optionsForm("Viagem manual",new String[]{"Início (dd/mm/aaaa hh:mm)","Fim (dd/mm/aaaa hh:mm)","Quilómetros","Recebido (€)","Custos (€)","Nota"},
                new String[]{formatDate(((s.start+59_999)/60_000)*60_000),formatDate(s.end==0?System.currentTimeMillis():s.end),"0","0","0",""},true,
                (f,platform,paid)->{store.addManualTrip(s.id,parseDate(f[0]),parseDate(f[1]),platform,paid,money(f[3]),money(f[4]),f[5],decimal(f[2]).doubleValue());render();});
        }).setNegativeButton("Cancelar",null).show();
    }
    private void insights(){
        LinearLayout c=card("Resumo por período");Spinner choice=new Spinner(this);String[] vals={"Hoje","Esta semana","Este mês","Tudo"};
        choice.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,vals));choice.setSelection(period);c.addView(choice);
        LocalDate day=LocalDate.now();long now=System.currentTimeMillis();ZoneId zone=ZoneId.systemDefault();
        long from=period==3?0:(period==0?day:period==1?day.minusDays(day.getDayOfWeek().getValue()-1):day.withDayOfMonth(1)).atStartOfDay(zone).toInstant().toEpochMilli();
        long shiftMs=0,tripMs=0,revenue=0,costs=0;double paidKm=0,emptyKm=0;int count=0;
        for(DriveStore.Shift s:store.shifts())shiftMs+=Math.max(0,Math.min(now,s.end==0?now:s.end)-Math.max(from,s.start));
        Map<String,Long> totals=new TreeMap<>();
        for(DriveStore.Trip t:store.trips())if(t.end>0&&t.end>=from&&t.end<=now){
            count++;tripMs+=Math.max(0,t.end-t.start);revenue+=t.revenueCents;costs+=t.costsCents;
            if(t.paid)paidKm+=t.meters;else emptyKm+=t.meters;
            totals.merge(t.platform,t.revenueCents,Long::sum);
        }
        choice.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onNothingSelected(android.widget.AdapterView<?> a){}
            @Override public void onItemSelected(android.widget.AdapterView<?> a,View b,int p,long id){if(period!=p){period=p;render();}}
        });
        gap(c,8);label(c,"Saldo registado    "+euros(revenue-costs),23,true);gap(c,4);
        label(c,"Recebido "+euros(revenue)+" · custos "+euros(costs)+" · "+count+" viagens fechadas",15,false);
        label(c,"Turno "+duration(shiftMs)+" · viagens "+duration(tripMs),15,false);
        label(c,"Com passageiro "+km(paidKm)+" · em vazio "+km(emptyKm),15,false);
        if(shiftMs>0)label(c,"Saldo por hora de turno: "+euros(Math.round((revenue-costs)*3_600_000d/shiftMs)),15,false);
        for(Map.Entry<String,Long> e:totals.entrySet())label(c,e.getKey()+" · recebido "+euros(e.getValue()),15,false);
        gap(c,5);label(c,"As viagens contam pelo dia em que terminam. Não inclui despesas que não registaste nem impostos.",13,false);
        gap(content,12);LinearLayout f=card("Preço mínimo");
        btn(f,"Simular preço de uma viagem",true,()->form("Preço mínimo a receber",new String[]{"Km com passageiro","Km vazios","Minutos totais","Custo €/km","Objetivo €/hora","Extras (€)"},
            new String[]{"0","0","30","0,25","15","0"},v->{
                BigDecimal distance=decimal(v[0]).add(decimal(v[1])), minutes=decimal(v[2]);
                if(minutes.signum()==0)throw new IllegalArgumentException("Os minutos devem ser superiores a zero.");
                BigDecimal sixty=BigDecimal.valueOf(60);
                BigDecimal fareCents=distance.multiply(decimal(v[3])).add(decimal(v[5])).multiply(sixty).add(minutes.multiply(decimal(v[4]))).movePointRight(2).divide(sixty,0,RoundingMode.CEILING);
                tell("Preço mínimo a receber",euros(fareCents.longValueExact())+" após comissão da plataforma, antes de impostos.");
            }));
    }
    private interface Fields{void accept(String[] values);}
    private interface RideFields{void accept(String[] values,String platform,boolean paid);}
    private void form(String title,String[] names,String[] defaults,Fields work){optionsForm(title,names,defaults,false,(f,p,b)->work.accept(f));}
    private void optionsForm(String title,String[] names,String[] defaults,boolean ride,RideFields work){
        LinearLayout fields=vertical();fields.setPadding(dp(16),dp(7),dp(16),dp(10));
        Spinner platform=new Spinner(this);
        CheckBox paid=new CheckBox(this);paid.setText("Com passageiro (se desmarcado: em vazio)");paid.setChecked(true);
        if(ride){label(fields,"Plataforma",14,false);platform.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,PLATFORMS));fields.addView(platform);fields.addView(paid);}
        int n=(ride&&names.length==1&&names[0].equals("Plataforma"))?0:names.length;
        EditText[] entries=new EditText[n];
        for(int i=0;i<n;i++){label(fields,names[i],14,false);EditText e=new EditText(this);e.setSingleLine(true);e.setText(defaults[i]);e.setContentDescription(names[i]);fields.addView(e);entries[i]=e;}
        ScrollView scroll=new ScrollView(this);scroll.addView(fields);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(scroll).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            String[] result=new String[entries.length];for(int i=0;i<result.length;i++)result[i]=entries[i].getText().toString().trim();
            try{work.accept(result,ride?(String)platform.getSelectedItem():"",paid.isChecked());dialog.dismiss();}
            catch(RuntimeException e){tell("Confere os valores",e.getMessage()==null?"Não foi possível gravar.":e.getMessage());}
        }));dialog.show();
    }
    private void chooseFile(int code,String name,String mime){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,code);}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=CSV&&request!=GPX&&request!=CSV_SHIFTS)||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();long exportTripId=exportId;exportId=0;
        new Thread(()->{
            try(DriveStore copy=new DriveStore(getApplicationContext()); OutputStream output=getContentResolver().openOutputStream(uri,"wt")){
                if(output==null)throw new IOException("O destino não abriu.");
                try(Writer writer=new OutputStreamWriter(output,StandardCharsets.UTF_8)){
                    if(request==CSV)TripExport.csv(writer,copy.trips());
                    else if(request==CSV_SHIFTS)TripExport.shiftsCsv(writer,copy.shifts());
                    else{DriveStore.Trip t=copy.trip(exportTripId);if(t==null)throw new IOException("Viagem não encontrada.");TripExport.gpx(writer,t,copy.points(t.id));}
                }
                runOnUiThread(()->{if(!isFinishing())tell("Exportado","O ficheiro foi guardado no destino que escolheste.");});
            }catch(Exception e){runOnUiThread(()->{if(!isFinishing())tell("Exportação interrompida","Não foi possível escrever o ficheiro por completo.");});}
        },"exportar").start();
    }
    private static BigDecimal decimal(String raw){
        String s=raw.trim().replace(',','.');
        if(!s.matches("[0-9]{1,6}(\\.[0-9]{1,4})?"))throw new IllegalArgumentException("Usa um número positivo simples, por exemplo 12,50.");
        return new BigDecimal(s);
    }
    private static long money(String raw){return decimal(raw).movePointRight(2).setScale(0,RoundingMode.HALF_UP).longValueExact();}
    private static String euros(long cents){return java.text.NumberFormat.getCurrencyInstance(PT).format(BigDecimal.valueOf(cents,2));}
    private static String km(double meters){return String.format(PT,"%.2f km",meters/1000);}
    private static String duration(long millis){long min=Math.max(0,millis/60_000);return String.format(PT,"%dh%02d",min/60,min%60);}
    private static String formatDate(long time){return DATE.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));}
    private static long parseDate(String text){try{return LocalDateTime.parse(text,DATE).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();}
        catch(DateTimeException e){throw new IllegalArgumentException("Formato de data: dd/mm/aaaa hh:mm.");}}
    private final class RouteView extends View{
        private final List<DriveStore.Point> points;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        RouteView(List<DriveStore.Point> p){super(MainActivity.this);points=p;setContentDescription("Traçado do percurso GPS");}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);canvas.drawColor(0xFFE4F2ED);
            double minX=180,minY=90,maxX=-180,maxY=-90;for(DriveStore.Point p:points){minX=Math.min(minX,p.lon);maxX=Math.max(maxX,p.lon);minY=Math.min(minY,p.lat);maxY=Math.max(maxY,p.lat);}
            double longitudeScale=Math.max(.01,Math.cos(Math.toRadians((minY+maxY)/2)));
            double width=Math.max(1,getWidth()-dp(20)),height=Math.max(1,getHeight()-dp(20));
            double scale=Math.min(width/Math.max(.00002,(maxX-minX)*longitudeScale),height/Math.max(.00002,maxY-minY));
            float previousX=0,previousY=0;int index=0;
            paint.setStrokeWidth(dp(3));paint.setStrokeCap(Paint.Cap.ROUND);
            for(DriveStore.Point p:points){
                float x=(float)(getWidth()/2d+(p.lon-(minX+maxX)/2)*longitudeScale*scale);
                float y=(float)(getHeight()/2d+((minY+maxY)/2-p.lat)*scale);
                paint.setColor(GREEN);
                if(index>0&&p.incrementalMeters>0)canvas.drawLine(previousX,previousY,x,y,paint);
                if(index==0||index==points.size()-1){paint.setColor(index==0?GREEN:0xFF965121);canvas.drawCircle(x,y,dp(5),paint);}
                previousX=x;previousY=y;index++;
            }
        }
    }
}
