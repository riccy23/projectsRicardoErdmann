#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <string.h>
#include "statuslist.h"
#include <sys/wait.h>
#include <errno.h>


StatusList* statuslist_head = NULL; //pointer that points at the first element of the list, otherwise points at NULL

//implentations of all the statuslist-functions

void sl_add_process(pid_t pid, pid_t pgid, char* prog){

    StatusList* new_element = (StatusList*) malloc(sizeof(StatusList)); //allocate memory for the new element

    if(new_element == NULL){ //checking if the memory allocation went well
        perror("malloc failed: ");
        return;
    }

    
    //setting all the needed data
    new_element->pid = pid;
    new_element->pgid = pgid;
    new_element->prog = malloc(1024);
    strncpy(new_element->prog, prog, 1024);
    new_element->status = -1; //-1 means that the process is in the 'running'-state
    

    new_element->next = NULL; //element just gets added so there is no next element

    
    if(statuslist_head == NULL){ //case if the statuslist is empty and the current element will be the first one in the list

        statuslist_head = new_element;
        new_element->prev = NULL;

    }else{ //case if there are already elements in the statuslist

        StatusList* current_element = statuslist_head;

        while(current_element->next != NULL){
            current_element = current_element->next;
        }
        current_element->next = new_element;
        new_element->prev = current_element;
    }
    //printf("%s %s",__func__, prog);

    
}



void sl_del_process(pid_t pid){
    
    //differentiation between all cases where an element could be delted

    if(statuslist_head == NULL){ //check if the statuslist even has any elements which could be deleted
        return;
    }

    if(statuslist_head->pid == pid){ //case when the element to be deleted is the first one in the list

        StatusList* delete_node = statuslist_head;

        if(delete_node->next == NULL){

            statuslist_head = NULL;

        }else{

            statuslist_head = delete_node->next;
            statuslist_head->prev = NULL;
            
        }

        free(delete_node);
        return;

    }else if(statuslist_head->next != NULL && statuslist_head->pid != pid){ //case if there is more than one element in the statuslist

        StatusList* current_element = statuslist_head;

        while(current_element != NULL && current_element->pid != pid){ //walk down the statuslist until the process to be deleted is found
            current_element = current_element->next;
        }

        if(current_element == NULL){ //no process was found with the given PID
            return;
        }

        if(current_element->next == NULL){ //case if the element to be deleted is also the last element in the statuslist

            current_element->prev->next = NULL;

        }else if(current_element->next != NULL){ //case if the element to be deleted is not the last element in the statuslist
            //adjust the references of the adjecent nodes
            current_element->next->prev = current_element->prev;
            current_element->prev->next = current_element->next;

        }

        free(current_element);

    }

    
}


void sl_update(){ //this function currently also deletes terminated processes right after termination was determined

    StatusList* current_element = statuslist_head;

    while(current_element != NULL){ //go through all the list elemnts

        StatusList* next_element = current_element->next; //remebering the next element before deleting the current one if needed

        if(current_element->status == -1){ //case when the current process is still running
            int status;
            pid_t res = waitpid(current_element->pid, &status, WNOHANG); //telling the process that we are waiting for him in a non blocking way

            if(res == -1){ //checking if waitpid syscall was successfull

                if(errno != ECHILD){
                    perror("waitpid failed: ");
                    exit(EXIT_FAILURE);
                }
                

            }else if(res > 0){ //case that this process has already terminated

                current_element->status = status; //setting the status as its returned from the kernel by waitpid
                sl_del_process(current_element->pid); //deleting the process from the statuslist because it has already terminated

            }
        }
        current_element = next_element;
    }

}


void sl_print(){
    printf("PID   PGID  STATUS         PROG\n");

    StatusList* current_element = statuslist_head;

    while (current_element != NULL) {
        printf("%-5d %-5d ", current_element->pid, current_element->pgid);

        if (current_element->status == -1) {
            printf("%-13s", "running");
        } else if (WIFEXITED(current_element->status)) {
            printf("exit(%d)      ", WEXITSTATUS(current_element->status));
        } else if (WIFSIGNALED(current_element->status)) {
            printf("signal(%d)    ", WTERMSIG(current_element->status));
        } else {
            printf("this should not happen...");
        }

        printf("%s\n", current_element->prog);
        current_element = current_element->next;
    }
}


void sl_correct_status(pid_t pid, int new_status){

    StatusList* current_element = statuslist_head;

    while(current_element != NULL){

        if(current_element->pid == pid){//check if the current process is the one we are looking for
            current_element->status = new_status; //set the new status 
            return;//leave the loop
        }

        current_element = current_element->next;
    }
}



void sl_refresh_statuses(){
    StatusList* current_element = statuslist_head;

    while (current_element != NULL){
        if (current_element->status == -1){ //check if the current process is still running

            int status;
            pid_t res = waitpid(current_element->pid, &status, WNOHANG); //wait for termination of the current child 
            if (res > 0) {
                current_element->status = status; //when child terminated just update the running status the the correct exit status
            }


        }
        current_element = current_element->next;
    }
}


void sl_remove_terminated(){
    StatusList* current_element = statuslist_head;
    StatusList* next_element;

    while (current_element != NULL){

        next_element = current_element->next;
        if (current_element->status != -1){ //check if the current element is still running

            sl_del_process(current_element->pid); //if its not running then it gets deleted

        }
        current_element = next_element;

    }
}





