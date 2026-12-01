TUNING_FAMILIES =  [
  {key:"guitar", label:"Guitar", hex:"G", heads:[
    {fam:"Guitar 6-string", inst:"guitar6", tunings:[
      {id:"g6std",   name:"Standard",       notes:["E2","A2","D3","G3","B3","E4"]},
      {id:"g6dropd", name:"Drop D",         notes:["D2","A2","D3","G3","B3","E4"]},
      {id:"g6openg", name:"Open G",         notes:["D2","G2","D3","G3","B3","D4"]},
      {id:"g6dadgad",name:"DADGAD",         notes:["D2","A2","D3","G3","A3","D4"]},
      {id:"g6half",  name:"Half step down", notes:["D#2","G#2","C#3","F#3","A#3","D#4"]}]},
    {fam:"Guitar 7-string", inst:"guitar7", tunings:[
      {id:"g7std",   name:"Standard", notes:["B1","E2","A2","D3","G3","B3","E4"]},
      {id:"g7dropa", name:"Drop A",   notes:["A1","E2","A2","D3","G3","B3","E4"]}]},
    {fam:"Guitar 12-string", inst:"guitar12", tunings:[
      {id:"g12std",  name:"Standard", notes:["E2","E3","A2","A3","D3","D4","G3","G4","B3","B3","E4","E4"]}]}]},
  {key:"bass", label:"Bass", hex:"B", heads:[
    {fam:"Bass 4-string", inst:"bass4", tunings:[
      {id:"b4std",   name:"Standard", notes:["E1","A1","D2","G2"]},
      {id:"b4dropd", name:"Drop D",   notes:["D1","A1","D2","G2"]}]},
    {fam:"Bass 5-string", inst:"bass5", tunings:[
      {id:"b5std",   name:"Standard", notes:["B0","E1","A1","D2","G2"]}]}]},
  {key:"uke", label:"Ukulele", hex:"U", heads:[
    {fam:"Ukulele", inst:"uke", tunings:[
      {id:"ukestd",  name:"Standard", notes:["G4","C4","E4","A4"]},
      {id:"ukebari", name:"Baritone", notes:["D3","G3","B3","E4"]}]}]},
  {key:"violin", label:"Violin family", hex:"V", heads:[
    {fam:"Violin", inst:"violin", tunings:[{id:"vstd", name:"Standard", notes:["G3","D4","A4","E5"]}]},
    {fam:"Cello",  inst:"cello",  tunings:[{id:"cstd", name:"Standard", notes:["C2","G2","D3","A3"]}]}]},
  {key:"mandolin", label:"Mandolin", hex:"M", heads:[
    {fam:"Mandolin", inst:"mandolin", tunings:[{id:"mstd", name:"Standard", notes:["G3","D4","A4","E5"]}]}]},
  {key:"banjo", label:"Banjo", hex:"B", heads:[
    {fam:"Banjo 5-string", inst:"banjo", tunings:[{id:"bnstd", name:"Open G", notes:["D3","G3","B3","D4","G4"]}]}]},
  {key:"chromatic", label:"Chromatic tuner", hex:"C", heads:[
    {fam:"Chromatic tuner", inst:"chromatic", tunings:[{id:"chrstd", name:"Chromatic", notes:["C3","C#3","D3","D#3","E3","F3","F#3","G3","G#3","A3","A#3","B3","C4","C#4","D4","D#4","E4","F4","F#4","G4","G#4","A4","A#4","B4"]}]}]}
];