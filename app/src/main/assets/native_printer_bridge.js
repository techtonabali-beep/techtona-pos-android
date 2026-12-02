(function(window){
  'use strict';
  var N=window.TechtonaAndroid;
  var pending={},count=0,stored=null,request=null;
  var defaults={idUser:0,url:'android://bluetooth',token:'android-native',
    receiptPrinter:'',printer:'',barcodePrinter:'',paper:'58',receiptCopies:1,
    receiptMode:'manual',autoPrint:false,
    receiptHeader:'TECHTONA POS TOKO\\nRetail & Fashion',receiptFooter:'Terima kasih'};
  function normalize(v){
    var c=Object.assign({},defaults,v||{});
    var local=N.getPrinterName()||'';
    c.printer=local;c.receiptPrinter=local;c.token='android-native';c.url='android://bluetooth';
    if(['auto','manual','off'].indexOf(c.receiptMode)<0)c.receiptMode=c.autoPrint?'auto':'manual';
    c.autoPrint=c.receiptMode==='auto';
    c.receiptCopies=Math.max(1,Math.min(5,Number(c.receiptCopies||1)));
    return c;
  }
  function config(){return normalize(stored);}
  function setMemoryConfig(c){stored=normalize(c);return config();}
  function loadConfig(force){
    if(request&&!force)return request;
    var base=window.APP_BASE_URL||'';
    request=fetch(base+'/printer/config',{credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json'}})
      .then(function(r){if(!r.ok)throw new Error('Gagal memuat pengaturan cetak dari web (HTTP '+r.status+')');return r.json();})
      .then(function(obj){
        if(!obj||obj.success===false||!obj.data)throw new Error((obj&&obj.message)||'Pengaturan printer tidak tersedia');
        stored=normalize(obj.data);return config();
      }).catch(function(e){request=null;throw e;});
    return request;
  }
  function printText(text,options) {
    options=options||{};
    return loadConfig(true).then(function(c){
      if(c.receiptMode==='off')throw new Error('Cetak nota dinonaktifkan oleh Admin via web POS.');
      if(!N.getPrinterName())throw new Error('Pilih printer di Menu APK → Printer Bluetooth.');
      return new Promise(function(resolve,reject){
        var id='p'+Date.now()+'_'+(++count);
        var timer=setTimeout(function(){delete pending[id];reject(new Error('Printer tidak merespons. Periksa Bluetooth.'));},35000);
        pending[id]={resolve:resolve,reject:reject,timer:timer};
        try {N.printText(id,String(text||''),Number(options.copies||c.receiptCopies||1));}
        catch(e){clearTimeout(timer);delete pending[id];reject(e);}
      });
    });
  }
  window.__TechtonaBTResolved=function(id,success,message){
    var p=pending[id]; if(!p)return;
    clearTimeout(p.timer);delete pending[id];
    if(success)p.resolve({success:true,message:message});
    else p.reject(new Error(message||'Gagal mengirim nota'));
  };
  function fetchJson(url) {
    return fetch(url,{credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json'}})
      .then(function(res){if(!res.ok)throw new Error('HTTP '+res.status);return res.json();})
      .then(function(json){if(!json || json.success===false)throw new Error((json&&json.message)||'Gagal memuat nota');return json.data;});
  }
  function sale(id){
    var base=window.APP_BASE_URL||'';
    return loadConfig(true).then(function(c){
      if(c.receiptMode==='off')throw new Error('Cetak nota dinonaktifkan oleh Admin via web POS.');
      return fetchJson(base+'/penjualan-apotik/print-receipt?id='+encodeURIComponent(id));
    }).then(function(data){return printText(data.text,{copies:data.copies||config().receiptCopies,job_name:data.job_name});});
  }
  function unsupported(){
    return Promise.reject(new Error('Cetak label TSPL tidak didukung oleh printer nota Bluetooth ESC/POS. Gunakan printer label tersendiri.'));
  }
  function toastError(message){
    if(window.Swal)window.Swal.fire({toast:true,position:'top-end',icon:'warning',title:'Printer Bluetooth: '+message,showConfirmButton:false,timer:4500});
    else console.warn('Printer Bluetooth: '+message);
  }
  window.NativePOSPrinterBridge={
    getConfig:config,
    loadConfig:loadConfig,
    setMemoryConfig:setMemoryConfig,
    status:function(){return Promise.resolve({online:!!N.getPrinterName(),version:'Techtona Android Bluetooth Web 1.2'});},
    printers:function(){return Promise.resolve({printers:N.getPrinterName()?[N.getPrinterName()]:[]});},
    printText:printText,
    printRaw:unsupported,
    printApotikSale:sale,
    autoPrintApotikSale:function(id){return loadConfig(true).then(function(c){return c.receiptMode==='auto'?sale(id):{skipped:true};});},
    printBarcodeLabel:unsupported,
    toastError:toastError
  };
  loadConfig(true).catch(function(){});
})(window);
